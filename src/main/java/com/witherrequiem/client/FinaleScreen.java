package com.witherrequiem.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import com.witherrequiem.WitherRequiem;
import com.witherrequiem.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * The credits of the run. The three layers of our title arrive as on the menu, then everyone's numbers and who made it.
 * A won run ends with the crew saying goodbye and running off; a lost one burns like a ruined record and goes dark. Both
 * end on the board of statistics.
 */
final class FinaleScreen extends Screen {
    private static final ResourceLocation MINECRAFT = art("title_minecraft"), REQUIEM = art("title_name"), HARDCORE = art("title_hardcore");
    /** Seconds: the good roll comes to rest, the bow, the punch, the turn and the run; the bad one sticks and burns out. */
    private static final float ROLL = 80, BOW = ROLL + .3F, PUNCH = BOW + 3, TURN = PUNCH + 1.4F, RUN = TURN + .5F,
            STICKS = 38, LOST = STICKS + 12;
    private static final net.minecraft.world.item.Item[] ICONS = {Items.IRON_PICKAXE, Items.GRASS_BLOCK, Items.LEATHER_BOOTS, Items.RABBIT_FOOT,
            Items.IRON_SWORD, Items.SKELETON_SKULL, Items.DIAMOND_SWORD, Items.SHIELD, Items.CRAFTING_TABLE, Items.CLOCK};

    /** What we play with, and who made each thing: {name, authors}, as their own files name them. */
    private static final String[][] MODS = {
            {"Cracker's Wither Storm Mod", "nonamecrackers2, Nazaru, Antimo & Welles"},
            {"WitherBean's Wither Storm Tweaks", "WitherBean"},
            {"Simple Voice Chat", "Max Henkel"},
            {"Sound Physics Remastered", "Sonic Ether, vlad2305m, Max Henkel, Saint"},
            {"Sophisticated Backpacks & Core", "P3pp3rF1y, Ridanisaurus"},
            {"Just Enough Items", "mezz"},
            {"Xaero's Minimap", "xaero96"},
            {"Inventory Tweaks Refoxed", "Yuitakaa, StanleyMines, Landmaster"},
            {"AppleSkin", "squeek"},
            {"Emotecraft, Player Animator, Bendy Lib", "KosmX"},
            {"Embeddium", "embeddedt, NanoLive, CaffeineMC"},
            {"Oculus", "NanoLive, coderbot, IMS212, FoundationGames"},
            {"ModernFix", "embeddedt"},
            {"FerriteCore", "malte0811"},
            {"Entity Culling", "tr7zw"},
    };
    private static final String[][] BORROWED = {
            {"Simple Radio", "CodinGlitch (GPLv3)"},
            {"Kevin MacLeod", "incompetech.com (CC BY 4.0)"},
    };
    private static final String[][] MOJANG = {
            {"Minecraft", "Mojang Studios"},
            {"Markus \"Notch\" Persson", "credit.creator"},
            {"Jens \"Jeb\" Bergensten", "credit.lead"},
            {"C418 & Lena Raine", "credit.music"},
            {"Minecraft Forge", "LexManos, cpw & the Forge team"},
    };

    private record Line(String text, float scale, int colour, float gap, java.util.UUID head) {}

    /** One of the crew at the goodbye: moved tick by tick by the game's own rules of running and jumping, in blocks. */
    private static final class Runner {
        final DragonActors.Actor who;
        float x, y, vx, vy, lastX, lastY;
        int rest;
        boolean gone;
        Runner(DragonActors.Actor who) { this.who = who; }
    }

    private final Net.FinaleMsg data;
    private final List<Line> lines = new ArrayList<>();
    private final List<Runner> crew = new ArrayList<>();
    private final List<String> marks = new ArrayList<>();
    private final Random chance = new Random();
    private SoundInstance song;
    private int ticks, leftAt, boardAt = -1;
    private float tall;

    FinaleScreen(Net.FinaleMsg data) {
        super(Component.translatable("witherrequiem.finale.title"));
        this.data = data;
    }

    private static ResourceLocation art(String name) { return new ResourceLocation(WitherRequiem.MOD_ID, "textures/gui/" + name + ".png"); }
    private static String time(int s) { return String.format("%d:%02d", s / 60, s % 60); }
    private static String letter(float mark) { return mark >= .85F ? "S" : mark >= .65F ? "A" : mark >= .45F ? "B" : mark >= .25F ? "C" : "D"; }

    private void add(String text, float scale, int colour, float gap) { add(text, scale, colour, gap, null); }

    private void add(String text, float scale, int colour, float gap, java.util.UUID head) {
        lines.add(new Line(text, scale, colour, gap, head));
        tall += gap;
    }

    private void section(String title, String[][] entries) {
        add(I18n.get(title), 1.4F, 0xFFFFFF, 54);
        for (var e : entries) {
            add(e[0], 1.15F, 0xF1E4FF, 28);
            add(e[1].startsWith("credit.") ? I18n.get("witherrequiem.finale." + e[1]) : e[1], .85F, 0xB48CE0, 13);
        }
    }

    @Override protected void init() {
        lines.clear();
        marks.clear();
        tall = 0;
        var players = data.stats().players();
        boolean good = data.good();
        add(I18n.get(good ? "witherrequiem.finale.won" : "witherrequiem.finale.lost"), 1.8F, good ? 0xFFE9C9 : 0xF05BFF, 30);
        var storm = data.stats().storm();
        if (storm.present()) add(I18n.get("witherrequiem.finale.storm", storm.phase(), time(storm.fightSeconds())), 1, 0xC77DFF, 30);
        add(I18n.get("witherrequiem.finale.crew"), 1.4F, 0xFFFFFF, 34);
        int most = players.stream().mapToInt(Net.PlayerStat::damage).max().orElse(0), standing = 0;
        int longest = Math.max(1, players.stream().mapToInt(Net.PlayerStat::aliveSeconds).max().orElse(1));
        for (var p : players) {
            // Half for what they did to it, half for lasting to the end.
            float mark = .5F * (most == 0 ? 0 : p.damage() / (float) most) + .25F * p.aliveSeconds() / longest + (p.dead() ? 0 : .25F);
            if (!p.dead()) standing++;
            marks.add(letter(mark));
            add(p.name(), 1.5F, 0xF1E4FF, 40, p.id());
            add(I18n.get("witherrequiem.stats.player", p.damage(), time(p.aliveSeconds())), 1, 0xC9B6E0, 14);
            if (p.dead()) add(p.cause().getString(), .9F, 0x8A7A9B, 12);
            add(I18n.get("witherrequiem.finale.mark"), .7F, 0xFFFFFF, 16);
            add(letter(mark), 2.6F, 0xF2C14E, 20);
        }
        add(I18n.get("witherrequiem.finale.team"), .9F, 0xFFFFFF, 48);
        add(letter(!good ? .2F : players.isEmpty() ? 1 : .55F + .45F * standing / players.size()), 5, 0xF2C14E, 34);
        add(I18n.get("witherrequiem.finale.made"), 1.4F, 0xFFFFFF, 54);
        for (int i = 1; i <= 4; i++)
            add(I18n.get("witherrequiem.finale.credit." + i), i % 2 == 1 ? 1.5F : .9F, i % 2 == 1 ? 0xF1E4FF : 0xB48CE0, i % 2 == 1 ? 28 : 14);
        section("witherrequiem.finale.mods", MODS);
        section("witherrequiem.finale.borrowed", BORROWED);
        section("witherrequiem.finale.mojang", MOJANG);
        add(I18n.get(good ? "witherrequiem.finale.thanks" : "witherrequiem.finale.nothanks"), 1.6F, 0xFFFFFF, 60);

        if (good && crew.isEmpty() && minecraft.level != null) {
            var names = new ArrayList<>(DragonActors.rehearsal != null ? DragonActors.rehearsal : players.stream().map(Net.PlayerStat::name).limit(8).toList());
            Collections.shuffle(names, chance); // a different line-up every time
            for (int i = 0; i < names.size(); i++) {
                Skins.fetch(names.get(i));
                var a = new DragonActors.Actor(minecraft.level, names.get(i), i);
                DragonActors.dress(a, minecraft.level);
                a.yBodyRot = a.yBodyRotO = a.yHeadRot = a.yHeadRotO = 180;
                crew.add(new Runner(a));
            }
        }
        if (song == null) {
            // Whatever was sounding, the Storm's own noise included, gives way: there is only the credits' song.
            minecraft.getMusicManager().stopPlaying();
            minecraft.getSoundManager().stop();
            song = new Song(data.good() ? SoundEvents.MUSIC_CREDITS.value() : Sounds.DEATH, !data.good());
            minecraft.getSoundManager().play(song);
        }
        if (boardAt >= 0) offer();
    }

    /** The roll's music; in a lost run it ends as a ruined record: it catches, drags lower and lower and goes out. */
    private final class Song extends AbstractTickableSoundInstance {
        Song(SoundEvent event, boolean repeats) {
            super(event, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            relative = true;
            attenuation = Attenuation.NONE;
            looping = repeats;
            volume = .7F;
        }
        @Override public void tick() {
            int t = FinaleScreen.this.ticks;
            if (data.good() || t < STICKS * 20) return;
            float p = burnt(t / 20F);
            boolean caught = t / 2 % 3 == 0 || t / 7 % 5 == 0;
            volume = Math.max(.0001F, .7F * (1 - p * p) * (caught ? .08F : 1));
            pitch = (1 - .5F * p) * (t / 5 % 2 == 0 ? 1.12F : .86F);
        }
    }

    private static float burnt(float t) { return Mth.clamp((t - STICKS) / (LOST - STICKS), 0, 1); }

    private void offer() {
        addRenderableWidget(Button.builder(Component.translatable(data.good() ? "witherrequiem.finale.back" : "witherrequiem.finale.leave"), b -> close())
                .bounds(width / 2 - 80, height - 26, 160, 20).build());
    }

    private void showBoard() {
        boardAt = ticks;
        minecraft.getSoundManager().stop(song);
        offer();
    }

    private void close() {
        minecraft.getSoundManager().stop(song);
        Finales.done();
        // Lost, there is nothing left to go back to: the way out is out.
        if (!data.good() && minecraft.level != null) {
            minecraft.level.disconnect();
            minecraft.clearLevel();
            minecraft.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
        } else {
            minecraft.setScreen(null);
        }
    }

    @Override public void tick() {
        ticks++;
        minecraft.getMusicManager().stopPlaying();
        if (boardAt >= 0) return;
        float t = ticks / 20F;
        if (!data.good()) {
            if (t >= LOST) showBoard();
            return;
        }
        for (int i = 0; i < crew.size(); i++) goodbye(i, t);
        if (leftAt == 0 && t > RUN && crew.stream().allMatch(r -> r.gone)) leftAt = ticks;
        if (leftAt > 0 && ticks >= leftAt + 16) showBoard();
    }

    private float base(int i, float space) { return width / 2F + (i - (crew.size() - 1) / 2F) * space; }
    private int size() { return Math.max(14, (int) (height * .072F)); }

    /** Standing, a bow, a punch at the end of the line, a turn, and off they sprint-jump one behind another. */
    private void goodbye(int i, float t) {
        var r = crew.get(i);
        var a = r.who;
        r.lastX = r.x;
        r.lastY = r.y;
        a.tickCount++;
        a.yBodyRotO = a.yBodyRot;
        a.yHeadRotO = a.yHeadRot;
        a.oAttackAnim = a.attackAnim;
        if (a.hurtTime > 0) a.hurtTime--;
        if (t >= BOW && t - .05F < BOW) Emotes.play(a, "bow");
        if (ticks == (int) (PUNCH * 20)) Emotes.play(a, null);
        float yaw = 180;
        boolean knocked = crew.size() > 1 && i == 0, hitter = crew.size() > 1 && i == 1;
        float blow = t - PUNCH - .5F;
        if (hitter && t >= PUNCH && blow < .7F) yaw = 265; // round to face the one at the end
        a.attackAnim = hitter && blow >= -.1F && blow < .25F ? Mth.clamp((blow + .1F) / .3F, 0, 1) : 0;
        if (knocked && ticks == (int) ((PUNCH + .6F) * 20)) {
            r.vx = -.26F;
            r.vy = .36F;
            a.hurtTime = 10;
        }
        if (t >= TURN) yaw = 90;
        boolean running = t >= RUN + (crew.size() - 1 - i) * .5F;
        boolean ground = r.y <= 0;
        if (running) {
            // The game's own numbers: a sprint of 0.28 blocks a tick, a jump of 0.42, gravity 0.08.
            r.vx = ground ? .28F : .36F;
            if (ground && r.rest-- <= 0) {
                r.vy = .42F;
                r.rest = chance.nextInt(4) == 0 ? 6 : 0;
            }
        }
        r.x += r.vx;
        r.y = Math.max(0, r.y + r.vy);
        r.vy = r.y > 0 ? (r.vy - .08F) * .98F : Math.max(0, r.vy);
        if (!running) r.vx *= r.y > 0 ? .91F : .55F;
        a.walkAnimation.update(running ? 1 : 0, .4F);
        a.yBodyRot = a.yBodyRot + Mth.wrapDegrees(yaw - a.yBodyRot) * .5F;
        a.yHeadRot = a.yHeadRot + Mth.wrapDegrees(yaw - a.yHeadRot) * .7F;
        if (base(i, size() * 1.5F) + r.x * size() > width + size()) r.gone = true;
        Emotes.tick(a);
    }

    /** As the inventory draws a player, but between ticks too: its own drawing only ever shows whole ones. */
    private void figure(GuiGraphics g, DragonActors.Actor a, float x, float y, int size, float partial) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 50);
        pose.mulPoseMatrix(new Matrix4f().scaling(size, size, -size));
        pose.mulPose(new Quaternionf().rotationZ((float) Math.PI));
        Lighting.setupForEntityInInventory();
        var dispatcher = minecraft.getEntityRenderDispatcher();
        dispatcher.setRenderShadow(false);
        a.setYRot(a.yBodyRot);
        a.setXRot(0);
        a.xRotO = 0;
        RenderSystem.runAsFancy(() -> dispatcher.render(a, 0, 0, 0, 0, partial, pose, g.bufferSource(), 15728880));
        g.flush();
        dispatcher.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }

    static void broken(GuiGraphics g, int w, int h, float hard) {
        var noise = new Random(System.currentTimeMillis() / 60);
        Glitch.tear(g, w, h, hard, noise);
        for (int i = 0; i < (int) (16 * hard); i++) {
            int x = noise.nextInt(Math.max(1, w)), y = noise.nextInt(Math.max(1, h)), wide = 12 + noise.nextInt(Math.max(1, w / 3)), tall = 1 + noise.nextInt(9);
            g.fill(x, y, x + wide, y + tall, new int[]{0xD0000000, 0x90C040FF, 0x80FF2050, 0x8020E0FF}[noise.nextInt(4)]);
        }
    }

    /** Holes eaten into the picture, their edges still glowing, as film does when it catches. */
    private void burn(GuiGraphics g, float p, float t) {
        for (int layer = 0; layer < 3; layer++) {
        var at = new Random(11);
        for (int i = 0; i < 26; i++) {
            int x = at.nextInt(Math.max(1, width)), y = at.nextInt(Math.max(1, height));
            float born = at.nextFloat() * .7F, most = height * (.08F + .2F * at.nextFloat());
            float radius = most * Mth.clamp((p - born) * 2.2F, 0, 1);
            if (radius < 2) continue;
            for (int dy = (int) -radius; dy <= radius; dy += 2) {
                float ragged = 1 + .25F * Mth.sin(dy * .35F + i) + .12F * Mth.sin(dy * 1.3F + t * 9);
                int half = (int) (Math.sqrt(radius * radius - dy * dy) * ragged);
                int glow = (Mth.sin(dy * .9F + t * 14 + i) > 0 ? 0xFFFF7A1E : 0xFFFFC04A);
                if (layer == 0) g.fill(x - half - 7, y + dy - 1, x + half + 7, y + dy + 3, 0xFF3A1004);
                else if (layer == 1) g.fill(x - half - 3, y + dy, x + half + 3, y + dy + 2, glow);
                else g.fill(x - half, y + dy, x + half, y + dy + 2, 0xFF080004);
            }
        }
        }
    }

    /** The title, put together as the menu does it: the name is pulled down, then the red word is dropped on top. */
    private void logos(GuiGraphics g, float t, float y, float wide) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(width / 2F, y + (float) Math.sin(t * 2) * 2, 0);
        float unit = wide / 1024F, shake = 0, land = t - 3.3F;
        if (land >= 0 && land < .45F) shake = Mth.sin(land * 60) * 7 * (1 - land / .45F);
        pose.scale(unit, unit, 1);
        pose.translate(-512 + shake, -147, 0);
        RenderSystem.enableBlend();
        float first = Fx.outBack(Fx.prog(t, .2F, .8F));
        if (first > 0) {
            pose.pushPose();
            pose.translate(512, 80, 0);
            pose.scale(first, first, 1);
            pose.translate(-512, -80, 0);
            g.blit(MINECRAFT, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
            pose.popPose();
        }
        float down = Fx.prog(t, 1, 1.5F);
        if (down > 0) {
            float ease = down * down * (3 - 2 * down), torn = down < 1 ? (float) Math.sin(t * 40) * 9 * (1 - down) : 0;
            pose.pushPose();
            pose.translate(torn - 12, -(1 - ease) * 110, 0);
            g.setColor(1, 1, 1, Math.min(1, down * 2));
            g.blit(REQUIEM, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
            g.setColor(1, 1, 1, 1);
            pose.popPose();
        }
        if (t >= 2.8F) {
            pose.pushPose();
            pose.translate(500, 169, 1);
            float x = 1, z = 1, solid = 1;
            if (land < 0) {
                float f = (t - 2.8F) / .5F;
                x = z = 1 + 2.6F * (1 - f * f * f);
                solid = Math.min(1, f * 2);
                pose.mulPose(Axis.ZP.rotationDegrees(-14 * (1 - f)));
            } else {
                float bounce = (float) (Math.exp(-land / .16) * Math.cos(land / .055));
                float beat = 1 + .04F * (float) Math.pow(Math.max(0, Math.sin(t * 6.6F)), 4);
                x = beat * (1 + .28F * bounce);
                z = beat * (1 - .32F * bounce);
                pose.mulPose(Axis.ZP.rotationDegrees((float) Math.sin(t * 1.4F) * 1.6F));
            }
            pose.scale(x, z, 1);
            pose.translate(-512, -169, 0);
            g.setColor(1, 1, 1, solid);
            g.blit(HARDCORE, 0, 0, 1024, 295, 0, 0, 1024, 295, 1024, 295);
            int glint = 320 + (int) (t * 1000 % 2600 / 2);
            if (land > .5F && glint < 700) {
                g.setColor(2.2F, 3, 3, 1);
                g.blit(HARDCORE, glint, 125, 22, 90, glint, 125, 22, 90, 1024, 295);
            }
            g.setColor(1, 1, 1, 1);
            pose.popPose();
        }
        pose.popPose();
    }

    /** The last words, letter by letter in a slow wave. */
    private void thanks(GuiGraphics g, Line line, float y, float unit, float t, float in) {
        boolean good = data.good();
        float size = line.scale() * unit * 1.35F, x = width / 2F - font.width(line.text()) * size / 2;
        for (int i = 0; i < line.text().length(); i++) {
            String letter = String.valueOf(line.text().charAt(i));
            float wide = font.width(letter) * size;
            float wave = (float) Math.sin(t * 3.2F - i * .45F);
            int colour = good ? Fx.lerpRgb(0xF2C14E, 0xFFFFFF, .5F + .5F * wave) : Fx.lerpRgb(0x8E3BC0, 0xF05BFF, .5F + .5F * wave);
            Fx.text(g, font, letter, x + wide / 2, y + wave * 3 * unit + (1 - in) * 20, size, colour, in, true);
            x += wide;
        }
        if (good) Fx.ash(g, width, height, -t * 2.5F, 60, .8F * in, 0xF2C14E);
    }

    private void panel(GuiGraphics g, float x, float y, float w, float h, int rim, float alpha) {
        g.fill((int) x, (int) y, (int) (x + w), (int) (y + h), Fx.argb(0x170A2B, .92F * alpha));
        g.fill((int) x, (int) y, (int) (x + w), (int) y + 2, Fx.argb(rim, alpha));
        g.fill((int) x, (int) (y + h) - 1, (int) (x + w), (int) (y + h), Fx.argb(rim, .35F * alpha));
        g.fill((int) x, (int) y, (int) x + 1, (int) (y + h), Fx.argb(rim, .35F * alpha));
        g.fill((int) (x + w) - 1, (int) y, (int) (x + w), (int) (y + h), Fx.argb(rim, .35F * alpha));
    }

    /** A card for each player, rising in turn: face, grade, and every count with its bar filling up. */
    private void board(GuiGraphics g, float since) {
        var players = data.stats().players();
        int columns = Math.min(players.size(), data.numbers().size()), rows = ICONS.length;
        int accent = data.good() ? 0xF2C14E : 0xF05BFF;
        float title = Fx.outBack(Fx.prog(since, 0, .5F));
        Fx.textFit(g, font, I18n.get("witherrequiem.finale.board"), width / 2F, 12, 1.5F * title, data.good() ? 0xFFE9C9 : accent, Math.min(1, title), true, width * .9F);
        float sweep = width * .4F * Fx.outCubic(Fx.prog(since, .2F, .6F));
        g.fill((int) (width / 2F - sweep / 2), 22, (int) (width / 2F + sweep / 2), 23, Fx.argb(accent, .9F));
        if (columns == 0) return;

        float labels = Math.min(130, width * .26F), gap = 4;
        float card = Math.min(120, (width - labels - 16 - gap * columns) / columns);
        float left = (width - (labels + columns * (card + gap))) / 2F;
        float top = 28, head = 46, line = Math.min(18, (height - 30 - top - head - 2) / rows);
        for (int r = 0; r < rows; r++) {
            float in = Fx.outCubic(Fx.prog(since, .25F + r * .07F, .4F));
            if (in <= .02F) continue;
            float y = top + head + line * r, x = left - (1 - in) * 60;
            if (r % 2 == 0) g.fill((int) x, (int) y, (int) (left + labels + columns * (card + gap)), (int) (y + line), Fx.argb(0xC080FF, .1F * in));
            var pose = g.pose();
            pose.pushPose();
            pose.translate(x + 2, y + line / 2 - Math.min(8, line / 2), 0);
            float icon = Math.min(1, line / 16);
            pose.scale(icon, icon, 1);
            g.renderItem(new ItemStack(ICONS[r]), 0, 0);
            pose.popPose();
            float wide = labels - 22;
            Fx.textFit(g, font, I18n.get("witherrequiem.finale.stat." + r), x + 20 + wide / 2, y + line / 2, .8F, 0xC9B6E0, in, true, wide);
        }
        for (int c = 0; c < columns; c++) {
            var p = players.get(c);
            float in = Fx.outBack(Fx.prog(since, .15F + c * .12F, .55F)), alpha = Math.min(1, in);
            if (alpha <= .02F) continue;
            float x = left + labels + c * (card + gap) + gap, y = top + (1 - in) * 40;
            panel(g, x, y, card, head + line * rows + 2, accent, alpha * .75F);
            Fx.head(g, p.id(), p.name(), (int) (x + card / 2 - 10), (int) (y + 5), 20, alpha);
            Fx.textFit(g, font, p.name(), x + card / 2, y + 33, .85F, 0xF1E4FF, alpha, true, card - 6);
            if (c < marks.size()) {
                float stamp = Fx.prog(since, 1.4F + c * .15F, .35F);
                if (stamp > 0) Fx.text(g, font, marks.get(c), x + card - 10, y + 12, 2 + 2.5F * (1 - Fx.outCubic(stamp)), 0xF2C14E, stamp, true);
            }
            for (int r = 0; r < rows; r++) {
                long best = 0;
                for (int other = 0; other < columns; other++) best = Math.max(best, data.numbers().get(other)[r]);
                long value = data.numbers().get(c)[r];
                float count = Fx.outCubic(Fx.prog(since, .6F + r * .07F, .9F)), ry = y + head + line * r;
                boolean tops = value == best && best > 0;
                if (best > 0)
                    g.fill((int) x + 3, (int) (ry + 1), (int) (x + 3 + (card - 6) * value / best * count), (int) (ry + line - 1),
                            Fx.argb(tops ? 0xF2C14E : 0x9A5CD0, (tops ? .32F : .28F) * alpha));
                Fx.text(g, font, String.valueOf(Math.round(value * count)), x + card / 2, ry + line / 2, .9F, tops ? 0xFFD873 : 0xEADCF7, alpha, true);
            }
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        float t = (ticks + partial) / 20F;
        boolean good = data.good();
        g.fillGradient(0, 0, width, height, good ? 0xFF140A28 : 0xFF0C0012, 0xFF000000);
        Fx.ash(g, width, height, good ? -t : t, 70, .5F, good ? 0xF1E4FF : 0x8A66B8);
        if (boardAt >= 0) {
            float since = (ticks - boardAt + partial) / 20F;
            board(g, since);
            super.render(g, mx, my, partial);
            float dark = 1 - Fx.prog(since, 0, .7F);
            if (dark > 0) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 400);
                g.fill(0, 0, width, height, Fx.argb(0, dark));
                g.pose().popPose();
            }
            return;
        }
        float shown = good ? t : Math.min(t, STICKS);
        // Burning, the roll jumps back on itself like a needle in a scratch.
        if (!good && t >= STICKS) shown = STICKS + (t * 3 % 1) * .5F;

        float logoWide = Math.min(width * .62F, 460), logoTall = logoWide * 295 / 1024;
        float unit = Math.max(.8F, height / 270F);
        float below = logoTall * .55F + 10;
        // It stops with the thanks still on screen, above the crew.
        float travel = Math.max(0, height * .36F + below + tall * unit * .9F - height * .4F);
        float scroll = Math.min(1, Math.max(0, shown - 5) / ((good ? ROLL : STICKS + 16) - 5)) * travel;
        float y = height * .36F - scroll;
        if (y + logoTall > 0) logos(g, t, y, logoWide);

        y += below;
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            y += line.gap() * unit * .9F;
            if (y < -30 || y > height + 10) continue;
            // Each line arrives from a side as it comes up, the first ones one after another.
            float in = Math.min(Fx.clamp((height - y) / (height * .16F)), Fx.prog(t, 3.6F + i * .12F, .5F));
            if (in <= .04F) continue;
            if (i == lines.size() - 1) { thanks(g, line, y, unit, t, in); continue; }
            float slide = (1 - Fx.outCubic(in)) * width * .12F * (i % 2 == 0 ? -1 : 1);
            float size = line.scale() * unit * (.6F + .4F * Fx.outBack(in));
            if (line.colour() == 0xF2C14E) size *= 1 + .06F * (float) Math.sin(t * 5 + i);
            float x = width / 2F + slide, wide = font.width(line.text()) * size;
            if (line.head() != null) {
                int face = (int) (14 * unit * (.6F + .4F * Fx.outBack(in)));
                float hop = (float) Math.abs(Math.sin(t * 3 + i)) * 2 * unit;
                Fx.head(g, line.head(), line.text(), (int) (x - wide / 2 - face - 4 * unit), (int) (y - face / 2F + 2 * unit - hop), face, in);
            }
            Fx.textFit(g, font, line.text(), x, y, size, line.colour(), in, true, width * .56F);
        }

        if (good) {
            float in = Fx.outCubic(Fx.prog(t, ROLL - 2.5F, 1.5F));
            if (in > 0) {
                int size = size();
                float ground = height * .84F + (1 - in) * height * .25F;
                for (int i = 0; i < crew.size(); i++) {
                    var r = crew.get(i);
                    if (r.gone) continue;
                    figure(g, r.who, base(i, size * 1.5F) + Mth.lerp(partial, r.lastX, r.x) * size, ground - Mth.lerp(partial, r.lastY, r.y) * size, size, partial);
                }
            }
            if (leftAt > 0) g.fill(0, 0, width, height, Fx.argb(0, Fx.clamp((ticks - leftAt + partial) / 16F)));
        } else if (t >= STICKS) {
            float p = burnt(t);
            broken(g, width, height, .45F + .55F * p);
            // In front of the letters, so the holes eat them.
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);
            burn(g, p, t);
            g.fill(0, 0, width, height, Fx.argb(0, p * p * p));
            g.pose().popPose();
        }
        super.render(g, mx, my, partial);
    }

    @Override public boolean shouldCloseOnEsc() { return false; }
    @Override public boolean isPauseScreen() { return false; }
}

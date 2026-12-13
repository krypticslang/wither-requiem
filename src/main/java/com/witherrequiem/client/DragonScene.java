package com.witherrequiem.client;

import com.witherrequiem.ModContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.level.Level;
import net.minecraft.util.Mth;

final class DragonScene {
    private static boolean active;
    private static FadingMusic track;
    private static int age;
    private static boolean cutOff;
    static void set(boolean value) {
        if (active == value) return;
        active = value; age = 0;
        if (value) cutOff = false;
        if (!active) silence();
    }
    static void tick() {
        var mc = Minecraft.getInstance();
        if (!active) return;
        if (mc.level == null || mc.level.dimension() != Level.END) { set(false); return; }
        if (ClientHooks.cinematicActive()) { silence(); return; }
        mc.getMusicManager().stopPlaying();
        if (cutOff) return;
        if (DragonCinema.waiting()) return;
        // The sound manager may discard the instance when the player changes an audio device.
        if (track == null || age % 40 == 0 && !mc.getSoundManager().isActive(track)) {
            track = new FadingMusic(ModContent.DRAGON_SONG.get(), .9F, 1.5F, .8F, true);
            mc.getSoundManager().play(track);
        }
        track.duck(DragonCinema.presenting() ? .55F : 1);
        age++;
    }
    static boolean playing() { return active; }
    /** Stops dead, without the fade, and does not come back this fight. */
    static void cut() {
        if (track != null) {
            var sounds = Minecraft.getInstance().getSoundManager();
            sounds.stop(track);
            // Where it was, a scrap of it caught on itself until it grinds to a stop.
            sounds.play(new FadingMusic(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(
                    new net.minecraft.resources.ResourceLocation(com.witherrequiem.WitherRequiem.MOD_ID, "dragon_skip")), .9F, .01F, .1F));
        }
        track = null;
        cutOff = true;
    }
    static void skip(int ticks) { if (track != null) track.skip(ticks); }
    private static void silence() { if (track != null) { track.fadeOut(); track = null; } }
    static void render(GuiGraphics g, int w, int h) {
        if (!active || age <= 0 || age > 270 || ClientHooks.cinematicActive()) return;
        var f = Minecraft.getInstance().font;
        float alpha = Mth.clamp(age / 24F,0,1) * Mth.clamp((270-age)/35F,0,1);
        float y = h*.23F, unit = h/260F;
        g.fillGradient(0,(int)(y-14*unit),w,(int)(y+10*unit),0,Fx.argb(0x10041C,.82F*alpha));
        g.fillGradient(0,(int)(y+10*unit),w,(int)(y+42*unit),Fx.argb(0x10041C,.82F*alpha),0);
        Fx.outlined(g,f,I18n.get("witherrequiem.dragon.speaker"),w*.5F,y,.85F*unit,0xCAA0FF,alpha,w*.8F);
        String a = I18n.get("witherrequiem.dragon.line1"), b = I18n.get("witherrequiem.dragon.line2");
        line(g,a,age-12,w,y+13*unit,unit,alpha);
        line(g,b,age-74,w,y+25*unit,unit,alpha);
    }
    private static void line(GuiGraphics g,String text,int ticks,int w,float y,float unit,float alpha) {
        if (ticks<=0) return;
        var f=Minecraft.getInstance().font;
        float scale=Math.min(unit,w*.9F/Math.max(1,f.width(text)));
        Fx.text(g,f,text.substring(0,Math.min(text.length(),ticks)),w*.5F,y,scale,0xF7EBFF,alpha,true);
    }
    private DragonScene() {}
}

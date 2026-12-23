package dev.mcoo.aerobatics.ui;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.GroundVehicleStatus;
import dev.flymetothemcoo.api.VehicleStatus;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.control.DriftScore;
import dev.mcoo.aerobatics.control.SlideMonitor;
import net.minecraft.network.chat.Component;
import dev.mcoo.aerobatics.integration.GroundProvider;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

public final class RacingHud {
    private static final Identifier DIAL=Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID,"textures/gui/road_dial.png");
    private static final Identifier DIGITS=Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID,"textures/gui/road_digits.png");
    private static final int WHITE=0xffffffff, CYAN=0xff60e0f6, PINK=0xffff4274, GOLD=0xffffd357;
    private final DriftScore score=new DriftScore();
    private final SlideMonitor slide = new SlideMonitor();
    private SlideMonitor.State motion = SlideMonitor.State.NORMAL;
    private static final Component LIMIT = Component.translatable("mcoo_like_jagger.ui.slide_limit");
    private static final Component SPIN = Component.translatable("mcoo_like_jagger.ui.spin_out");
    private String owner;
    private boolean hidden,failed;
    private GroundVehicleStatus ground;
    private VehicleStatus vehicle;
    private String fuel,health,chain,award,total,multiplier,angle,gear;
    private static final String[] AIDS={"ABS","TCS","ESC","CS"};
    private float needle;
    private int interventions;
    private String revs;
    private float displaySpeed;

    private void visible(boolean active) {
        if (hidden!=active) FlyMeApi.setVehicleHudPanelVisible(!active);
        hidden=active;
    }

    public void clear() {
        visible(false);
        owner=null;
        needle=0;
        score.reset();
        slide.reset();
        motion = SlideMonitor.State.NORMAL;
        ground=null;
        vehicle=null;
    }

    public void tick(Minecraft client) {
        var cfg=AerobaticsClient.settings();
        if (failed || !cfg.racingHud || !cfg.groundEnabled || client.player==null || !client.player.isPassenger()) {
            clear();
            return;
        }
        if (client.gui.screen()!=null || client.gui.overlay()!=null || client.isPaused()) {
            visible(false);
            return;
        }
        var g=FlyMeApi.currentGroundStatus().orElse(null);
        var v=FlyMeApi.currentVehicleStatus().orElse(null);
        if (g==null || v==null || !g.instanceId().equals(v.instanceId()) || !GroundProvider.owns(g.instanceId())
                || !Float.isFinite(g.speedKmh())) {
            clear();
            return;
        }
        if (!g.instanceId().equals(owner)) clear();
        ground=g;
        vehicle=v;
        owner=g.instanceId();
        visible(!client.gui.hud.isHidden());
        var telemetry = GroundProvider.telemetry();
        interventions = telemetry.interventions();
        int rpm = telemetry.rpm();
        needle=Math.clamp((float)rpm/Math.max(1,telemetry.redline()),0,1);
        revs=(rpm+25)/50*50+" RPM";
        var pose=FlyMeApi.currentVehicleAttitude().orElse(null);
        displaySpeed=pose!=null && owner.equals(pose.instanceId())
                ? (float)(Math.hypot(pose.velocityX(),pose.velocityZ())*72) : g.speedKmh();
        int selected=telemetry.gear();
        gear=g.reversing() || selected<0 ? "R" : selected>0 ? Integer.toString(selected) : g.speedKmh()<.36f ? "N":"D";
        fuel=percent(v.fuelRatio());
        health=percent(v.healthRatio());
        angle=g.drifting() && Float.isFinite(g.driftAngleDeg()) ? Math.round(Math.abs(g.driftAngleDeg()))+"°":"--";
        motion = slide.update(g.onGround(), g.reversing(), displaySpeed / 3.6, g.forwardSpeedMps(), g.driftAngleDeg(), telemetry.serverSpin());
        if (motion == SlideMonitor.State.SPIN) score.breakChain();
        else score.tick(g.drifting() && g.forwardSpeedMps()>0 && !g.reversing(),g.onGround(),displaySpeed,g.driftAngleDeg());
        chain=Long.toString(score.chain());
        total="TOTAL  "+score.total();
        award="+"+score.award();
        multiplier="x"+score.multiplier();
    }

    private static String percent(float ratio) {
        return Float.isFinite(ratio) ? Math.round(ratio*100)+"%":"--";
    }

    public void draw(GuiGraphicsExtractor gui) {
        if (!hidden || ground==null) return;
        try {
            drawDial(gui);
            drawScore(gui);
        } catch (RuntimeException ex) {
            clear();
            failed=true;
            org.slf4j.LoggerFactory.getLogger(RacingHud.class).warn("Racing HUD disabled",ex);
        }
    }

    private void drawDial(GuiGraphicsExtractor gui) {
        var pose=gui.pose();
        var font=Minecraft.getInstance().font;
        float size=Math.clamp(Math.min(gui.guiWidth()/570f,gui.guiHeight()/350f),.65f,1.2f);
        int speed=Math.clamp(Math.round(displaySpeed),0,999);
        float progress=needle;
        pose.pushMatrix();
        try {
            pose.translate(gui.guiWidth()-72*size,gui.guiHeight()-77*size).scale(size);
            gui.blit(RenderPipelines.GUI_TEXTURED,DIAL,-64,-64,0,0,128,128,512,512,512,512);
            pose.pushMatrix();
            try {
                pose.rotate((float)Math.toRadians(135+270*progress));
                gui.fill(44,-2,62,2,0x800b1626);
                gui.fill(43,-1,62,1,progress>=.75f ? PINK : CYAN);
            } finally { pose.popMatrix(); }
            var cfg=AerobaticsClient.settings();
            centered(gui,revs,0,-40,.78f,progress>=.85f ? PINK : WHITE);
            gui.centeredText(font,cfg.manualGears ? "MT":"AT",0,-28,WHITE);
            centered(gui,gear,0,-8,2,WHITE);
            gui.centeredText(font,angle,-32,-4,ground.drifting()?CYAN:WHITE);
            gui.centeredText(font,"KM/H",32,-4,WHITE);
            for(int i=0, divisor=100;i<3;i++,divisor/=10) {
                int digit=speed/divisor%10;
                int color=i<2 && speed<divisor ? 0x70ffffff : WHITE;
                gui.blit(RenderPipelines.GUI_TEXTURED,DIGITS,-30+i*20,21,digit*80,0,20,30,80,120,800,120,color);
            }
            int left=gui.guiWidth()<440 ? -59 : -129;
            int y=gui.guiWidth()<440 ? -84 : -13;
            chip(gui,left,y,"FUEL",fuel,vehicle.lowFuelAlert()?GOLD:WHITE);
            chip(gui,left,y+14,"DUR",health,vehicle.lowHealthAlert()?PINK:WHITE);
            int flags=interventions;
            int enabled=(cfg.roadAbs?1:0)|(cfg.roadTcs?2:0)|(cfg.roadEsc?4:0)|(cfg.counterAssist?8:0);
            if (!GroundProvider.telemetry().wheelFrame()) enabled &= ~3;
            int x=-(Integer.bitCount(enabled)-1)*12;
            for(int i=0;i<AIDS.length;i++) {
                if ((enabled & (1<<i))==0) continue;
                boolean active=(flags & (1<<i))!=0;
                gui.fill(x-11,53,x+11,65,active?GOLD:0x90202a34);
                gui.text(font,AIDS[i],x-font.width(AIDS[i])/2,55,active?0xff2a220b:0xffbcc4cb,false);
                x+=24;
            }
        } finally { pose.popMatrix(); }
    }

    private static void chip(GuiGraphicsExtractor gui,int x,int y,String name,String value,int color) {
        var font=Minecraft.getInstance().font;
        gui.outline(x,y,30,12,0xaaffffff);
        gui.centeredText(font,name,x+15,y+2,WHITE);
        gui.text(font,value,x+61-font.width(value),y+2,color);
    }

    private void drawScore(GuiGraphicsExtractor gui) {
        int x=gui.guiWidth()/2, y=Math.max(21,gui.guiHeight()/8);
        var font=Minecraft.getInstance().font;
        if (motion == SlideMonitor.State.SPIN) {
            gui.centeredText(font, SPIN, x, y, PINK);
            return;
        }
        if (motion == SlideMonitor.State.LIMIT) gui.centeredText(font, LIMIT, x, y+42, GOLD);
        if(score.grace()>0) {
            int width=font.width(chain)*2+9+font.width(multiplier)*2;
            int left=x-width/2;
            centered(gui,chain,left+font.width(chain),y,2,WHITE);
            centered(gui,multiplier,left+width-font.width(multiplier),y,2,GOLD);
            gui.fill(x-49,y+21,x+49,y+23,0x70334050);
            gui.fill(x-49,y+21,x-49+98*score.grace()/60,y+23,score.grace()==60?GOLD:CYAN);
            gui.centeredText(font,score.grace()==60 ? "DRIFT":"DRIFT CHAIN",x,y+28,WHITE);
        } else if(score.award()>0) centered(gui,award,x,y,2,CYAN);
        if(score.total()>0 && (score.grace()>0 || score.award()>0)) gui.centeredText(font,total,x,y-13,WHITE);
    }

    private static void centered(GuiGraphicsExtractor gui,String text,int x,int y,float scale,int color) {
        var pose=gui.pose();
        pose.pushMatrix();
        try {
            pose.translate(x,y).scale(scale);
            gui.centeredText(Minecraft.getInstance().font,text,0,0,color);
        } finally { pose.popMatrix(); }
    }
}

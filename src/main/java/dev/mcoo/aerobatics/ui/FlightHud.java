package dev.mcoo.aerobatics.ui;

import dev.mcoo.aerobatics.control.ShipPilot;
import dev.mcoo.aerobatics.integration.FlightProvider.HudState;
import dev.mcoo.aerobatics.integration.FlightProvider.RotorHud;
import dev.mcoo.aerobatics.integration.FlightProvider.ShipHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class FlightHud {
    private static final int LAND_HOLD = ShipPilot.CONFIRM_TICKS;

    private FlightHud() {}

    public static void draw(GuiGraphicsExtractor gui, HudState hud) {
        if (hud instanceof RotorHud(String status)) {
            var label = net.minecraft.network.chat.Component.translatable("mcoo_like_jagger.ui.heli_" + status);
            gui.centeredText(Minecraft.getInstance().font, label, gui.guiWidth()/2, gui.guiHeight()-62, 0xff91ffe2);
            return;
        }
        if (!(hud instanceof ShipHud state)) return;
        // Vanilla draws its 15x15 crosshair at ((w-15)/2, (h-15)/2) with the '+' centered at (+7, +7).
        int cx=(gui.guiWidth()-15)/2+7, cy=(gui.guiHeight()-15)/2+7, radius=Math.min(55,cy/3);
        int launch = state.launch();
        int landTicks = state.landTicks();
        if (launch > 0 || landTicks > 0 || state.fine() || state.coasting() || state.unsupported()) {
            String key = launch > 0 ? (launch == LAND_HOLD ? "launch" : "launch_hold")
                    : state.landing() ? (state.descending() ? "landing_down" : state.settling() ? "landing_hold" : "landing_brake")
                    : landTicks > 0 ? "landing_confirm" : state.coasting() ? "coasting" : state.unsupported() ? "coast_unavailable" : "precision";
            var font = Minecraft.getInstance().font;
            var label = net.minecraft.network.chat.Component.translatable("mcoo_like_jagger.ui." + key);
            int progress = Math.max(launch,landTicks);
            int y = gui.guiHeight()-62;
            int left = gui.guiWidth()/2 - font.width(label)/2 + (progress > 0 ? 8 : 0);
            if (progress > 0) arc(gui,left-11,y+4,5,-90,360*progress/LAND_HOLD,0xff91ffe2);
            gui.text(font,label,left,y,0xff91ffe2);
        }
        if (!state.tether() || state.landing() || launch > 0) return;
        int x=Math.round(state.cursor().pullX()*radius), y=Math.round(state.cursor().pullY()*radius);
        int len=(int)Math.hypot(x,y);
        symmetricCorners(gui,cx,cy,8,26,38,0xdde8fbff);
        if (len>5) symmetricBrackets(gui,cx,cy,radius,8,0x9974d9ea);
        for(int i=10;i<len-5;i++) {
            int u=cx+Math.round((float)x*i/len), v=cy+Math.round((float)y*i/len);
            gui.fill(u,v,u+1,v+1,((70+170*i/len)<<24)|0x73eaff);
        }
        if(len>2) arc(gui,cx+x,cy+y,4,0,360,0xff79efff);
    }

    private static int symRound(double value) {
        return (int)Math.copySign(Math.floor(Math.abs(value)+.5), value);
    }

    /** Draw four quadrant arcs with exact mirror symmetry around (cx, cy). */
    private static void symmetricCorners(GuiGraphicsExtractor gui,int cx,int cy,int r,int start,int span,int color) {
        int steps=Math.max(1,(int)Math.ceil(Math.toRadians(span)*r));
        int[] xs=new int[steps+1], ys=new int[steps+1];
        for(int i=0;i<=steps;i++) {
            double a=Math.toRadians(start+(double)span*i/steps);
            xs[i]=symRound(r*Math.cos(a));
            ys[i]=symRound(r*Math.sin(a));
        }
        // Symmetric outward backing first so bright pixels are never clipped and the centroid stays exact.
        for(int i=0;i<=steps;i++) {
            int dx=xs[i], dy=ys[i], ox=dx>=dy?dx+1:dx, oy=dy>dx?dy+1:dy;
            dot(gui,cx+ox,cy+oy,0x8004212b); dot(gui,cx-ox,cy+oy,0x8004212b);
            dot(gui,cx+ox,cy-oy,0x8004212b); dot(gui,cx-ox,cy-oy,0x8004212b);
        }
        for(int i=0;i<=steps;i++) {
            int dx=xs[i], dy=ys[i];
            dot(gui,cx+dx,cy+dy,color); dot(gui,cx-dx,cy+dy,color);
            dot(gui,cx+dx,cy-dy,color); dot(gui,cx-dx,cy-dy,color);
        }
    }

    /** Draw four cardinal outer brackets with exact mirror symmetry around (cx, cy). */
    private static void symmetricBrackets(GuiGraphicsExtractor gui,int cx,int cy,int r,int halfAngle,int color) {
        int steps=Math.max(1,(int)Math.ceil(Math.toRadians(halfAngle)*r));
        int[] major=new int[steps+1], minor=new int[steps+1];
        for(int i=0;i<=steps;i++) {
            double a=Math.toRadians((double)halfAngle*i/steps);
            major[i]=symRound(r*Math.cos(a));
            minor[i]=symRound(r*Math.sin(a));
        }
        for(int i=0;i<=steps;i++) {
            int m=major[i]+1, n=minor[i];
            dot(gui,cx+m,cy+n,0x8004212b); dot(gui,cx-m,cy+n,0x8004212b);
            dot(gui,cx+n,cy+m,0x8004212b); dot(gui,cx+n,cy-m,0x8004212b);
            if (n!=0) {
                dot(gui,cx+m,cy-n,0x8004212b); dot(gui,cx-m,cy-n,0x8004212b);
                dot(gui,cx-n,cy+m,0x8004212b); dot(gui,cx-n,cy-m,0x8004212b);
            }
        }
        for(int i=0;i<=steps;i++) {
            int m=major[i], n=minor[i];
            dot(gui,cx+m,cy+n,color); dot(gui,cx-m,cy+n,color);
            dot(gui,cx+n,cy+m,color); dot(gui,cx+n,cy-m,color);
            if (n!=0) {
                dot(gui,cx+m,cy-n,color); dot(gui,cx-m,cy-n,color);
                dot(gui,cx-n,cy+m,color); dot(gui,cx-n,cy-m,color);
            }
        }
    }

    private static void dot(GuiGraphicsExtractor gui,int x,int y,int color) {
        gui.fill(x,y,x+1,y+1,color);
    }

    private static void arc(GuiGraphicsExtractor gui,int x,int y,int r,int start,int span,int color) {
        int steps=Math.max(1,(int)Math.ceil(Math.toRadians(span)*r));
        for(int i=0;i<=steps;i++) {
            double a=Math.toRadians(start+(double)span*i/steps);
            int u=x+symRound(r*Math.cos(a)), v=y+symRound(r*Math.sin(a));
            gui.fill(u,v+1,u+1,v+2,0x8004212b);
            gui.fill(u,v,u+1,v+1,color);
        }
    }
}

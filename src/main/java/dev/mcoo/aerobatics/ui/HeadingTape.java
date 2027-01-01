package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import net.minecraft.client.Minecraft;
import java.util.Locale;

import static dev.mcoo.aerobatics.ui.PanelElements.*;

/** Camera azimuth, zero at north. Minimized instruments take over this space. */
final class HeadingTape extends OreWidget {
    private static final String[] COMPASS = {"N","NE","E","SE","S","SW","W","NW"};
    private final VisionMotion stage;
    private int last = -1;
    private LiteralText heading;
    private float textWidth;

    HeadingTape(ComponentContext context, VisionMotion stage) {
        super(context);
        this.stage = stage;
    }

    @Override public void renderForeground(IRenderContext g) {
        var mc = Minecraft.getInstance();
        if (stage.hasChips() || mc.level == null) return;
        float yaw = mc.gameRenderer.mainCamera().yRot()+180;
        int degrees = Math.floorMod(Math.round(yaw),360);
        if (degrees != last) {
            last = degrees;
            heading = new LiteralText(String.format(Locale.ROOT,"%03d°  %s", degrees,COMPASS[(degrees+22)/45%8]));
            textWidth = context.textMeasurer().measure(heading,TypeRole.BODY,0).width();
        }
        float x = bounds().x()+bounds().width()/2, y = bounds().y();
        text(g, heading, x-textWidth/2, y+3, TypeRole.BODY, ColorRole.ACCENT_HIGHLIGHT);
        rect(g, x-62,y+34,124,.75f,0x72d5dfdf);
        float step = yaw/5;
        int centre = Math.round(step);
        for (int i=centre-10; i<=centre+10; i++) {
            float h = i%6==0 ? 10 : i%3==0 ? 6 : 3;
            rect(g, x+(i-step)*6-.5f,y+34-h,1,h,i%3==0 ? 0xffe5e7e3 : 0x95acb7b4);
        }
        glyph(g,x-4,y+17,8,5,"M0 0H24L12 24Z",Panel.AMBER);
    }
}

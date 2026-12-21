package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreDivider;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreTabs;
import dev.hiore.components.OreToggle;
import dev.hiore.components.Orientation;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import java.util.ArrayList;
import java.util.List;
import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

final class GroundPage {
    private final AerobaticsScreen screen;
    private final ComponentContext context;
    private final Settings settings;
    private OreLabel status;

    GroundPage(AerobaticsScreen screen, ComponentContext context, Settings settings) {
        this.screen = screen;
        this.context = context;
        this.settings = settings;
    }

    private void quickSetup(int index) {
        settings.roadAbs=index!=2;
        settings.roadTcs=settings.roadEsc=settings.counterAssist=index==0;
        settings.manualGears=false;
        settings.groundEnabled=true;
        screen.changed();
        screen.roadSection(RoadPage.QUICK.ordinal());
    }

    void build(RoadPage roadPage, String carId, BindingEditor editor) {
        screen.label(tr("road_enable"), TypeRole.HEADING, LEFT, 35, 510);
        status = screen.label("", TypeRole.LABEL, LEFT, 55, 510);
        var mode = screen.put(new OreToggle(context), 552, 39, 32, 20);
        mode.setOn(settings.groundEnabled);
        mode.setEnabled(AerobaticsClient.groundAvailable());
        mode.setOnChanged(on -> { settings.groundEnabled = on; screen.changed(); });
        var sections=new OreTabs(context,OreTabs.TabPlacement.TOP,List.of(
                OreTabs.Tab.of(new LiteralText(tr("quick"))),OreTabs.Tab.of(new LiteralText(tr("aids"))),
                OreTabs.Tab.of(new LiteralText(tr("road_details")))));
        sections.setSizing(OreTabs.TabSizing.EQUAL);
        sections.select(roadPage.ordinal());
        sections.setOnSelect(screen::roadSection);
        screen.put(sections,LEFT,77,560,26);
        String scope=carId==null ? tr("road_defaults") : tr("road_car",carId.substring(0,Math.min(8,carId.length())));
        screen.label(scope,TypeRole.LABEL,LEFT,435,560);
        if (roadPage == RoadPage.QUICK) {
            screen.label(tr("quick_choose"),TypeRole.HEADING,LEFT,127,560);
            for (int i=0;i<3;i++) {
                int choice=i, y=161+i*48;
                screen.button(tr("drive_"+i),LEFT,y,105,()->quickSetup(choice)).setEnabled(AerobaticsClient.groundAvailable());
                boolean noWheels=AerobaticsClient.groundAvailable() && !dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
                screen.label(tr((noWheels && i<2 ? "drive_basic_":"drive_desc_")+i),TypeRole.BODY,147,y+5,433);
            }
            screen.put(new OreDivider(context,Orientation.HORIZONTAL),LEFT,303,560,2);
            screen.toggle("manual",LEFT,325,settings.manualGears,v->settings.manualGears=v);
            screen.toggle("racing_hud",RIGHT,325,settings.racingHud,v->settings.racingHud=v);
            screen.label(tr("shift_help"),TypeRole.LABEL,LEFT,358,560);
            if(AerobaticsClient.serverEditor()) {
                screen.toggle("linked_editor",LEFT,379,settings.linkedEditor,v->settings.linkedEditor=v);
                screen.label(tr("editor_help"),TypeRole.LABEL,LEFT,408,560);
            } else screen.label(tr("road_edit"),TypeRole.LABEL,LEFT,387,560);
            return;
        }
        if (roadPage == RoadPage.AIDS) {
            boolean wheels=AerobaticsClient.groundAvailable() && dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
            if (wheels) {
                roadOption("abs",125,settings.roadAbs,v->settings.roadAbs=v);
                roadOption("tcs",167,settings.roadTcs,v->settings.roadTcs=v);
            } else screen.label(tr("no_wheels"),TypeRole.BODY,LEFT,145,560);
            roadOption("esc",209,settings.roadEsc,v->settings.roadEsc=v);
            roadOption("counter",251,settings.counterAssist,v->settings.counterAssist=v);
            roadOption("follow",293,settings.driftCamera,v->settings.driftCamera=v);
            roadOption("dynamic",335,settings.dynamicCamera,v->settings.dynamicCamera=v);
            if (wheels) screen.label(tr(dev.mcoo.aerobatics.integration.GroundProvider.wheelsAvailable()
                    ? "wheels_on":"wheels_wait"),TypeRole.LABEL,LEFT,392,560);
            return;
        }
        screen.put(new OreDivider(context, Orientation.VERTICAL),279,132,2,209);
        editor.build(context);
        screen.label(tr("stick_curve"),TypeRole.HEADING,LEFT,131,230);
        screen.slider("stick_curve", settings.groundCurve, 0, -1, 1, "%+.2f", v -> settings.groundCurve = v,
                LEFT, 166, 232, new ArrayList<>());
        for (int i=0;i<6;i++) screen.label(tr("pad_road_"+i),TypeRole.LABEL,LEFT,212+i*20,245);
        screen.buildCamera();
    }

    private void roadOption(String key,int y,boolean value,java.util.function.Consumer<Boolean> apply) {
        screen.toggle(key,LEFT,y,value,apply);
        screen.label(tr(key+"_help"),TypeRole.LABEL,RIGHT-20,y+5,300);
    }

    void refreshStatus() {
        String state=tr(!AerobaticsClient.groundAvailable() ? "road_old" : settings.groundEnabled ? "road_ready" : "road_off");
        boolean wheels=AerobaticsClient.groundAvailable() && dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
        if (settings.groundEnabled) state+="   "+(settings.manualGears?"MT":"AT")+(wheels && settings.roadAbs?"  ABS":"")
                +(wheels && settings.roadTcs?"  TCS":"")+(settings.roadEsc?"  ESC":"")+(settings.counterAssist?"  "+tr("counter"):"");
        updateText(status,state);
    }
}

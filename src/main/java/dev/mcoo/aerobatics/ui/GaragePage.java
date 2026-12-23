package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.Orientation;
import dev.hiore.components.OreDivider;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreSlider;
import dev.hiore.components.OreTabs;
import dev.hiore.components.SliderMode;
import dev.hiore.components.TextAlign;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.config.WorkshopDraft;
import dev.mcoo.aerobatics.config.WorkshopDraft.Page;
import net.minecraft.client.Minecraft;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.minecraft.network.chat.Component;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

/** A detached tuning draft, committed only on explicit submission. */
final class GaragePage {
    private final AerobaticsScreen screen;
    private final ComponentContext context;
    private final Selection garage;
    private final String carId;
    private final Settings settings;
    private final List<Runnable> resetTuning = new ArrayList<>();
    private OreLabel hint, tuneSummary;

    GaragePage(AerobaticsScreen screen, ComponentContext context, Selection garage) {
        this.screen = screen;
        this.context = context;
        this.garage = garage;
        carId = garage.id();
        settings = garage.draft();
    }

    void build() {
        screen.label(tr("garage_tune"),TypeRole.HEADING,LEFT,18,400);
        screen.label(garage.name()+"   /   "+carId.substring(0,Math.min(8,carId.length())),TypeRole.BODY,LEFT,44,540);
        screen.put(new OreDivider(context,Orientation.HORIZONTAL),LEFT,68,560,2);
        var workshop = garage.workshop();
        if (workshop != null) {
            var tabs = new OreTabs(context, OreTabs.TabPlacement.TOP, java.util.Arrays.stream(Page.values())
                    .map(page -> OreTabs.Tab.of(new LiteralText(tr("workshop_" + page.name())))).toList());
            tabs.setSizing(OreTabs.TabSizing.EQUAL);
            tabs.select(workshop.page().ordinal());
            tabs.setOnSelect(index -> {
                if (index == workshop.page().ordinal()) return;
                workshop.select(Page.values()[index]);
                rebuild();
            });
            screen.put(tabs, LEFT, 77, 560, 26);
            screen.button(tr("workshop_restore"), 424, 16, 160, () -> {
                workshop.restorePage(settings);
                rebuild();
            });
        }
        if (workshop == null || workshop.page() == Page.BASIC) buildBasic();
        else buildAdvanced(workshop);
        hint=screen.label(tr(garage.submit()==null ? "garage_hint":"server_hint"),TypeRole.BODY,LEFT,407,560);
        screen.button(tr("garage_back"),LEFT,463,128,screen::onClose);
        screen.button(tr(garage.submit()==null ? "garage_save":"server_submit"),436,463,148,this::saveGarage);
    }

    private void rebuild() {
        Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(garage));
    }

    private void buildAdvanced(WorkshopDraft workshop) {
        screen.label(tr("workshop_scope"), TypeRole.LABEL, LEFT, 122, 560);
        int x = LEFT;
        for (var preset : WorkshopDraft.Preset.values()) {
            screen.button(tr("preset_" + preset.name().toLowerCase(Locale.ROOT)), x, 144, 134, () -> {
                workshop.apply(preset);
                rebuild();
            });
            x += 142;
        }
        int i = 0;
        tuneSummary = screen.label("", TypeRole.LABEL, LEFT, 381, 560);
        var resets = new ArrayList<Runnable>();
        for (var axis : WorkshopDraft.Axis.values()) {
            if (axis.page != workshop.page() || !workshop.editable(axis)) continue;
            int left = (i % 2 == 0) ? LEFT : RIGHT + 12;
            screen.slider("axis_" + axis.name(), workshop.get(axis) * 100.0, 0, axis.min()*100, 100,
                    "%+.1f%%", value -> {
                        workshop.set(axis, (float)(value / 100));
                        refreshTuneSummary();
                    }, left, 179 + (i / 2)*39, 268, resets);
            i++;
        }
        refreshTuneSummary();
        screen.label(tr("help_" + workshop.page().name()), TypeRole.LABEL, LEFT, 435, 560);
    }

    private void buildBasic() {
        screen.put(new OreDivider(context,Orientation.VERTICAL),279,115,2,234);
        var base=garage.drive();
        String type=base==null ? "" : base[0]==0 ? "RWD" : base[0]==1 ? "FWD" : "AWD";
        screen.label(tr("drive_tab")+"   "+type,TypeRole.HEADING,RIGHT,125,280);
        if (base==null) screen.label(tr("drive_none"),TypeRole.BODY,RIGHT,172,280);
        else {
            if (base[0]>0 && base[0]<1) driveSlider("front_bias",base[0],settings.frontBias,20,5,95,155,v->settings.frontBias=v);
            else screen.label(tr("drive_fixed"),TypeRole.BODY,RIGHT,172,280);
            driveSlider("power_lock",base[1],settings.powerLock,35,0,100,222,v->settings.powerLock=v);
            driveSlider("coast_lock",base[2],settings.coastLock,35,0,100,289,v->settings.coastLock=v);
        }

        boolean tuneSupported = garage.submit()!=null || AerobaticsClient.groundAvailable()
                && dev.mcoo.aerobatics.integration.GroundProvider.supportsTuning();
        screen.label(tr("road_tune"), TypeRole.HEADING, LEFT, 125, 232);
        var tuneSliders = new ArrayList<OreSlider>(5);
        var tuneLabels = new ArrayList<OreLabel>(5);
        String[] tuneKeys = {"tune_gear", "tune_drift", "tune_brake", "tune_susp", "tune_steer"};
        double[] initial = {settings.groundGear, settings.groundDrift, settings.groundBrake,
                settings.groundSuspension, settings.groundSteering};
        DoubleConsumer[] setters = {
            v -> settings.groundGear = v, v -> settings.groundDrift = v, v -> settings.groundBrake = v,
            v -> settings.groundSuspension = v, v -> settings.groundSteering = v
        };
        var link = new dev.mcoo.aerobatics.config.TuningLink();
        double[] minB=garage.min(), maxB=garage.max();
        boolean[] syncing = {false};
        java.util.function.Consumer<double[]> display = values -> {
            syncing[0] = true;
            try {
                boolean stock=garage.submit()==null && java.util.Arrays.stream(values).allMatch(v->v==0);
                for (int i = 0; i < values.length; i++) {
                    double v = stock ? 0 : Math.clamp(values[i], minB[i], maxB[i]);
                    setters[i].accept(v);
                    initial[i] = v;
                    double span=maxB[i]-minB[i];
                    tuneSliders.get(i).setValue(span==0 ? 0 : (float)Math.clamp((v-minB[i])/span,0,1));
                    tuneLabels.get(i).setText(new LiteralText(signedPct((int) Math.round(v * 100))));
                }
                refreshTuneSummary();
            } finally { syncing[0] = false; }
        };
        for (int i = 0; i < 5; i++) {
            int idx = i, top = 169 + 35 * i;
            screen.label(tr(tuneKeys[i]), TypeRole.BODY, LEFT, top, 182);
            OreLabel val = screen.put(new OreLabel(context, new LiteralText(String.format(Locale.ROOT, "%+.0f%%", initial[i] * 100)),
                    TypeRole.LABEL, LabelOverflow.ELLIPSIS, 48, 1, TextAlign.END), LEFT + 184, top + 1, 48, 10);
            OreSlider s = screen.put(new OreSlider(context, SliderMode.CONTINUOUS), LEFT, top + 13, 232, 16);
            s.setValue((float) ((initial[i] + 1.0) / 2.0));
            s.setEnabled(tuneSupported && minB[i]<maxB[i]);
            s.setOnChanged(fraction -> {
                if (syncing[0]) return;
                double next = Math.round((minB[idx]+fraction*(maxB[idx]-minB[idx]))*100.0)/100.0;
                display.accept(link.move(initial, idx, next, minB, maxB));
            });
            tuneSliders.add(s);
            tuneLabels.add(val);
        }
        java.util.function.Consumer<double[]> applyPreset = preset -> {
            link.reset();
            display.accept(preset);
            if (java.util.Arrays.stream(preset).allMatch(v->v==0)) resetTuning.forEach(Runnable::run);
        };
        String[] presetNames = {"preset_stock", "preset_drift", "preset_race", "preset_offroad"};
        double[][] presets = {
            {0, 0, 0, 0, 0},
            {-0.35, 0.85, 0.65, 0.35, 0.55},
            {0.45, -0.80, -0.60, 0.75, -0.30},
            {-0.55, -0.25, -0.20, -0.85, 0.20}
        };
        for (int i = 0; i < 4; i++) {
            double[] preset = presets[i];
            screen.button(tr(presetNames[i]), LEFT + i * 59, 141, 55, () -> applyPreset.accept(preset))
                    .setEnabled(tuneSupported);
        }

        tuneSummary=screen.label("",TypeRole.LABEL,LEFT,371,560);
        display.accept(initial);
    }

    private void saveGarage() {
        if (garage.submit()!=null) {
            if (garage.submit().test(settings)) screen.onClose();
            else updateText(hint,tr("submit_failed"));
            return;
        }
        try { AerobaticsClient.saveTune(carId,settings); }
        catch (java.io.IOException ex) {
            updateText(hint,Component.translatable("mcoo_like_jagger.state.save_failed").getString());
            return;
        }
        screen.onClose();
    }

    private void driveSlider(String key,float base,double offset,int range,int low,int high,int y,DoubleConsumer set) {
        double stock=base*100.0, min=Math.max(low,stock-range),max=Math.min(high,stock+range);
        screen.slider(key,Math.clamp(stock+offset*range,min,max),stock,min,max,"%.1f%%",
                v->{ set.accept(Math.clamp((v-stock)/range,-1,1)); refreshTuneSummary(); },RIGHT,y,280,resetTuning);
        screen.label(tr(key+"_help"),TypeRole.LABEL,RIGHT,y+38,280);
    }

    private void refreshTuneSummary() {
        if (tuneSummary == null) return;
        boolean supported = garage.submit()!=null || AerobaticsClient.groundAvailable()
                && dev.mcoo.aerobatics.integration.GroundProvider.supportsTuning();
        if (!supported) {
            updateText(tuneSummary, tr("tune_old"));
            return;
        }
        if (garage.workshop() != null) {
            // Old preview percentages do not describe FlyMe 1.9's effective vehicle.
            updateText(tuneSummary, tr("workshop_summary", signedPct((int)Math.round(settings.groundGear*100)),
                    signedPct((int)Math.round(settings.groundSteering*100)), garage.workshop().changes()));
            return;
        }
        if (settings.groundGear == 0 && settings.groundDrift == 0 && settings.groundBrake == 0
                && settings.groundSuspension == 0 && settings.groundSteering == 0
                && settings.frontBias==0 && settings.powerLock==0 && settings.coastLock==0) {
            updateText(tuneSummary, tr("tune_stock"));
            return;
        }
        int topPct = (int) Math.round(settings.groundGear * 22);
        int accelPct = (int) Math.round(-settings.groundGear * 28);
        int driftPct = (int) Math.round(settings.groundDrift * 32);
        int suspPct = (int) Math.round(settings.groundSuspension * 40);
        updateText(tuneSummary, tr("tune_summary", signedPct(topPct), signedPct(accelPct),
                signedPct(driftPct), signedPct(suspPct)));
    }

    private static String signedPct(int pct) {
        return pct == 0 ? "0%" : String.format(Locale.ROOT, "%+d%%", pct);
    }
}

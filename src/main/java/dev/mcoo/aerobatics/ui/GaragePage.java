package dev.mcoo.aerobatics.ui;

import dev.hiore.components.LiteralText;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreSlider;
import dev.hiore.components.SliderMode;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.config.WorkshopDraft;
import dev.mcoo.aerobatics.config.WorkshopDraft.Page;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

/** A detached tuning draft, committed only on explicit submission. */
final class GaragePage {
    private static final String[] SYMBOLS = {"tune", "wheel", "spring", "power"};
    private static final double[][] PRESETS = {
            {0, 0, 0, 0, 0},
            {-0.35, 0.85, 0.65, 0.35, 0.55},
            {0.45, -0.80, -0.60, 0.75, -0.30},
            {-0.55, -0.25, -0.20, -0.85, 0.20}
    };
    private final AerobaticsScreen screen;
    private final Selection garage;
    private final String carId;
    private final Settings settings;
    private final List<Runnable> resetTuning = new ArrayList<>();
    private OreLabel hint, tuneSummary;

    GaragePage(AerobaticsScreen screen, Selection garage) {
        this.screen = screen;
        this.garage = garage;
        carId = garage.id();
        settings = garage.draft();
    }

    void build(Panel nav, Panel links, Panel header, Panel tabs, Panel body, Panel footer) {
        var workshop = garage.workshop();
        Page page = workshop == null ? Page.BASIC : workshop.page();
        nav.label(tr("garage_tune"), TypeRole.LABEL, 10, 5, 124);
        for (var target : Page.values()) {
            if (workshop == null && target != Page.BASIC) continue;
            new NavItem(nav, "workshop_" + target, SYMBOLS[target.ordinal()], tr("workshop_" + target),
                    page == target, () -> {
                        if (target == page) return;
                        workshop.select(target);
                        screen.rebuild();
                    }, 0, 25 + target.ordinal() * 42, 136, 36);
        }
        header.label(tr("workshop_" + page), TypeRole.TITLE, 0, 1, 382);
        header.label(garage.name() + "   /   " + carId.substring(0, Math.min(8, carId.length())),
                TypeRole.LABEL, 0, 30, 384);
        if (workshop != null) {
            header.button(tr("workshop_restore"), 394, 10, 140, () -> {
                workshop.restorePage(settings);
                screen.rebuild();
            });
        }
        links.rule(4, 0, 128);
        links.label(tr("draft"), TypeRole.BODY, 4, 10, 128).setColorOverride(ColorRole.ACCENT_HIGHLIGHT);
        links.note(tr(page == Page.BASIC ? (garage.submit() == null ? "garage_hint" : "server_hint") : "workshop_scope"),
                4, 29, 128, 5);
        tuneSummary = tabs.note("", 306, 5, 270, 2);
        if (page == Page.BASIC) buildBasic(tabs, body);
        else buildAdvanced(tabs, body, workshop);
        hint = footer.note(tr(page == Page.BASIC ? "basic_help" : "help_" + page), 0, 3, 352, 2);
        footer.button(tr("garage_back"), 360, 2, 76, screen::onClose);
        footer.button(tr(garage.submit() == null ? "garage_save" : "server_submit"), 446, 2, 130, this::saveGarage)
                .setVariant(ButtonVariant.PRIMARY);
    }

    private void presets(Panel tabs, IntConsumer apply, boolean enabled) {
        for (var preset : WorkshopDraft.Preset.values()) {
            int i = preset.ordinal();
            tabs.button(tr("preset_" + preset.name().toLowerCase(Locale.ROOT)), 76 * i, 3, 68, () -> apply.accept(i))
                    .setEnabled(enabled);
        }
    }

    private void buildAdvanced(Panel tabs, Panel body, WorkshopDraft workshop) {
        presets(tabs, index -> {
            workshop.apply(WorkshopDraft.Preset.values()[index]);
            screen.rebuild();
        }, true);
        int i = 0;
        var card = body.card(0, 0, 576, 298);
        var resets = new ArrayList<Runnable>();
        for (var axis : WorkshopDraft.Axis.values()) {
            if (axis.page != workshop.page() || !workshop.editable(axis)) continue;
            int left = i % 2 == 0 ? 16 : 304;
            card.slider("axis_" + axis.name(), workshop.get(axis) * 100.0, 0, axis.min() * 100, 100,
                    "%+.1f%%", value -> {
                        workshop.set(axis, (float)(value / 100));
                        refreshTuneSummary();
                    }, left, 23 + (i / 2) * 55, 256, resets);
            i++;
        }
        refreshTuneSummary();
    }

    private void buildBasic(Panel tabs, Panel body) {
        var right = body.card(294, 0, 282, 298);
        var base = garage.drive();
        String type = base == null ? "" : base[0] == 0 ? "RWD" : base[0] == 1 ? "FWD" : "AWD";
        right.heading("drive_tab");
        right.value(type, 200, 16, 66);
        if (base == null) right.note(tr("drive_none"), 16, 60, 250, 3);
        else {
            if (base[0] > 0 && base[0] < 1)
                driveSlider(right, "front_bias", base[0], settings.frontBias, 20, 5, 95, 48, v -> settings.frontBias = v);
            else right.note(tr("drive_fixed"), 16, 57, 250, 3);
            driveSlider(right, "power_lock", base[1], settings.powerLock, 35, 0, 100, 130, v -> settings.powerLock = v);
            driveSlider(right, "coast_lock", base[2], settings.coastLock, 35, 0, 100, 212, v -> settings.coastLock = v);
        }
        boolean tuneSupported = garage.submit()!=null || AerobaticsClient.groundAvailable()
                && dev.mcoo.aerobatics.integration.GroundProvider.supportsTuning();
        var left = body.card(0, 0, 282, 298);
        left.heading("road_tune");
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
            int idx = i, top = 48 + 48 * i;
            left.label(tr(tuneKeys[i]), TypeRole.BODY, 16, top, 192);
            OreLabel val = left.value("", 208, top, 58);
            OreSlider s = left.put(new OreSlider(left.components(), SliderMode.CONTINUOUS), 16, top + 15, 250, 16);
            s.setEnabled(tuneSupported && minB[i]<maxB[i]);
            s.setOnChanged(fraction -> {
                if (syncing[0]) return;
                double next = Math.round((minB[idx]+fraction*(maxB[idx]-minB[idx]))*100.0)/100.0;
                display.accept(link.move(initial, idx, next, minB, maxB));
            });
            tuneSliders.add(s);
            tuneLabels.add(val);
        }
        presets(tabs, index -> {
            link.reset();
            display.accept(PRESETS[index].clone());
            if (index == 0) resetTuning.forEach(Runnable::run);
        }, tuneSupported);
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

    private void driveSlider(Panel right, String key,float base,double offset,int range,int low,int high,int y,DoubleConsumer set) {
        double stock=base*100.0, min=Math.max(low,stock-range),max=Math.min(high,stock+range);
        right.slider(key,Math.clamp(stock+offset*range,min,max),stock,min,max,"%.1f%%",
                v->{ set.accept(Math.clamp((v-stock)/range,-1,1)); refreshTuneSummary(); },16,y,250,resetTuning);
        right.note(tr(key+"_help"), 16, y + 36, 250, 3);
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

package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.OreDivider;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreToggle;
import dev.hiore.components.OreWidget;
import dev.hiore.components.Orientation;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

final class FlightPage {
    private final AerobaticsScreen screen;
    private final ComponentContext context;
    private final Settings settings;
    private final List<Runnable> resetTuning = new ArrayList<>();
    private OreToggle assist;
    private OreLabel status, assistStatus;

    FlightPage(AerobaticsScreen screen, ComponentContext context, Settings settings) {
        this.screen = screen;
        this.context = context;
        this.settings = settings;
    }

    void build(Page page) {
        switch (page) {
            case FLIGHT -> buildSwitches();
            case SHIP -> buildShip();
            case HELI -> buildHeli();
            case GROUND -> throw new IllegalArgumentException("Expected a flight page");
        }
        screen.put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, 116, 560, 2);
        if (page == Page.FLIGHT) buildTuning();
    }

    private void buildHeli() {
        screen.toggle("heli_mode",LEFT,38,settings.heliEnabled,v -> settings.heliEnabled=v);
        screen.toggle("heli_hud",RIGHT,38,settings.heliHud,v -> settings.heliHud=v);
        screen.label(tr("heli_pad"),TypeRole.BODY,LEFT,74,550);
        screen.label(tr("heli_mouse"),TypeRole.BODY,LEFT,94,550);
        screen.label(tr("tuning"),TypeRole.HEADING,LEFT,131,132);
        slider("heli_pitch",settings.heliPitch,Settings.HELI_PITCH,.01,.5,"%.2f°/px",v -> settings.heliPitch=v);
        slider("heli_roll",settings.heliRoll,Settings.HELI_ROLL,.01,.5,"%.2f°/px",v -> settings.heliRoll=v);
        slider("response",settings.heliResponse,.44,.15,.85,"%.2f",v -> settings.heliResponse=v);
        slider("heli_step",settings.heliStep,Settings.HELI_STEP,.005,.05,"%.3f",v -> settings.heliStep=v);
        screen.button(tr("reset_tuning"),158,129,98,() -> {resetTuning.forEach(Runnable::run);screen.changed();});
    }

    private void buildShip() {
        screen.toggle("star_mode",LEFT,28,settings.spaceshipEnabled,v -> settings.spaceshipEnabled=v);
        screen.toggle("star_tether",RIGHT,28,settings.shipTether,v -> settings.shipTether=v);
        screen.toggle("star_level",LEFT,57,settings.shipLevel,v -> settings.shipLevel=v);
        screen.toggle("star_hud",RIGHT,57,settings.shipHud,v -> settings.shipHud=v);
        screen.label(tr("tuning"), TypeRole.HEADING, LEFT, 131, 132);
        slider("sensitivity", settings.shipSensitivity,.15,.01,1,"%.2f°/px", v -> settings.shipSensitivity=v);
        slider("landing_height",settings.landingHeight,10,0,32,"%.0f",v -> settings.landingHeight=Math.round(v));
        screen.button(tr("reset_tuning"),158,129,98,() -> { resetTuning.forEach(Runnable::run); screen.changed(); });
        screen.toggle("star_bank",LEFT,86,settings.shipBank,v -> settings.shipBank=v);
        screen.toggle("star_motion",RIGHT,86,settings.shipMotion,v -> settings.shipMotion=v);
        screen.toggle("star_fov",LEFT,233,settings.shipFov,v -> settings.shipFov=v);
        for (int i=0;i<5;i++) screen.label(tr("star_pad_"+i),TypeRole.BODY,LEFT,258+i*18,248);
    }

    private void buildSwitches() {
        screen.label(tr("enabled"), TypeRole.HEADING, LEFT, 35, 510);
        status = screen.label("", TypeRole.LABEL, LEFT, 53, 510);
        OreToggle enabled = screen.put(new OreToggle(context), 552, 39, 32, 20);
        enabled.setOn(AerobaticsClient.enabled());
        enabled.setOnChanged(on -> {
            AerobaticsClient.setEnabled(on);
            screen.changed();
        });
        screen.label(tr("assist"), TypeRole.HEADING, LEFT, 73, 510);
        assistStatus = screen.label("", TypeRole.LABEL, LEFT, 91, 510);
        assist = screen.put(new OreToggle(context), 552, 77, 32, 20);
        assist.setOn(settings.assist);
        assist.setOnChanged(on -> {
            settings.assist = on;
            screen.changed();
        });
        // OreToggle disables input but paints the same track in both states.
        screen.put(new OreWidget(context) {
            @Override public boolean contains(float x, float y) { return false; }
            @Override public void renderForeground(IRenderContext ctx) {
                if (!assist.isEnabled()) {
                    int surface = context.theme().color(ColorRole.SURFACE_CARD);
                    ctx.submitPixelRect(bounds(), 0x99000000 | (surface & 0x00ffffff));
                }
            }
        }, 20, 69, 568, 37);
    }

    private void buildTuning() {
        screen.label(tr("tuning"), TypeRole.HEADING, LEFT, 131, 132);
        resetTuning.clear();
        Settings defaults = new Settings();
        slider("sensitivity", settings.sensitivity, defaults.sensitivity, .01, 1, "%.2f°/px", v -> settings.sensitivity = v);
        slider("response", settings.response, defaults.response, .05, .30, "%.2f", v -> settings.response = v);
        slider("damping", settings.damping, defaults.damping, .10, .85, "%.2f", v -> settings.damping = v);
        slider("trim", settings.trim, defaults.trim, -15, 15, "%.1f°", v -> settings.trim = v);
        slider("stick_curve", settings.stickCurve, defaults.stickCurve, -1, 1, "%+.2f", v -> settings.stickCurve = v);
        screen.button(tr("reset_tuning"), 158, 129, 98, () -> {
            resetTuning.forEach(Runnable::run);
            screen.changed();
        });
    }

    private void slider(String title, double initial, double fallback, double min, double max,
                        String format, DoubleConsumer update) {
        screen.slider(title, initial, fallback, min, max, format, update,
                LEFT, 158 + ROW * resetTuning.size(), 232, resetTuning);
    }

    void refreshStatus() {
        if (assist == null) return;
        assist.setEnabled(AerobaticsClient.enabled());
        updateText(status, AerobaticsClient.status());
        updateText(assistStatus, AerobaticsClient.assistStatus());
    }
}

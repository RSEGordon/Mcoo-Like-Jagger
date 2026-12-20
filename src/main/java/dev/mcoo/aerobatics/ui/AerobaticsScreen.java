package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.Fabric26Clipboard;
import dev.hiore.adapter262.Fabric26KeybindBridge;
import dev.hiore.adapter262.Fabric26ResourceProvider;
import dev.hiore.adapter262.Fabric26SoundBridge;
import dev.hiore.adapter262.Fabric26TextMeasurer;
import dev.hiore.adapter262.Fabric26TextSource;
import dev.hiore.adapter262.Fabric26TimeSource;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.hiore.api.FitPolicy;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.ControlSize;
import dev.hiore.components.KeyConflictPolicy;
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.Orientation;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreDivider;
import dev.hiore.components.OreIconButton;
import dev.hiore.components.OreIcons;
import dev.hiore.components.OreKeybind;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModSwitcherDrawer;
import dev.hiore.components.OreSlider;
import dev.hiore.components.OreSurface;
import dev.hiore.components.OreToggle;
import dev.hiore.components.OreTabs;
import dev.hiore.components.OreWidget;
import dev.hiore.components.SliderMode;
import dev.hiore.components.SurfaceVariant;
import dev.hiore.components.TextAlign;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.components.platform.IKeybindBridge;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.OreTokens;
import dev.hiore.theme.Space;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.integration.FlightProvider;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** A single local settings screen, reachable from either the HiOre drawer or a key mapping. */
public final class AerobaticsScreen extends Screen {
    private static final String ID = AerobaticsClient.MOD_ID + ":settings";
    private static final String UI = AerobaticsClient.MOD_ID + ".ui.";
    private static final int LEFT = 24, RIGHT = 304, ROW = 38;
    private static final int CAMERA_TOP = 354;
    record Selection(String id,String name,double[] min,double[] max,float[] drive,
                     Settings draft, java.util.function.Predicate<Settings> submit) {}
    public static void registerPreviewEditor() {
        dev.mcoo.aerobatics.integration.PreviewApi.register(()->AerobaticsClient.settings().groundEnabled,
                (id,name,min,max,drive)->Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(
                        new Selection(id,name,min,max,drive,AerobaticsClient.settings().draft(id),null))));
    }
    private final Selection garage;
    private final Settings settings;
    private final boolean road;
    private final int roadPage;
    private final String carId;
    private final boolean ship;
    private final boolean heli;
    private final KeyMapping[] bindings;
    private final OreKeybind[] keyFields;
    private final List<Runnable> resetTuning = new ArrayList<>();
    private HiOreHost host;
    private ComponentContext context;
    private OreToggle assist;
    private OreLabel status, assistStatus, hint, tuneSummary;
    private boolean showingCaptureHint;
    private int pendingSave;
    private int contentOffset;

    private AerobaticsScreen() {
        this(AerobaticsClient.driving() ? 1 : AerobaticsClient.spaceshipPiloting() ? 2 : AerobaticsClient.helicopter() ? 3 : 0);
    }

    private AerobaticsScreen(int page) {
        this(page,0);
    }

    private AerobaticsScreen(int page,int roadPage) {
        this(page,roadPage,null);
    }

    AerobaticsScreen(Selection selection) { this(1,0,selection); }

    private AerobaticsScreen(int page,int roadPage,Selection selection) {
        super(Component.literal(selection==null ? "Mcoo Like Jagger" : tr("garage_tune")));
        garage=selection;
        settings=garage==null ? AerobaticsClient.settings() : garage.draft();
        road = page == 1;
        this.roadPage = roadPage;
        carId = garage!=null ? garage.id() : road ? currentCar() : null;
        if (road && garage==null) settings.selectCar(carId);
        ship = page == 2;
        heli = page == 3;
        bindings = heli ? AerobaticsClient.heliBindings() : ship ? AerobaticsClient.shipBindings() : road ? AerobaticsClient.groundBindings() : AerobaticsClient.bindings();
        keyFields = new OreKeybind[bindings.length];
    }

    public static void register() {
        HiOreScreenRegistry.register(new HiOreScreenRegistry.Entry(ID, new LiteralText("Mcoo Like Jagger"),
                OreIcons.DOT, null, 110, () -> Minecraft.getInstance().player != null, () -> {
                    Minecraft client = Minecraft.getInstance();
                    if (!(client.gui.screen() instanceof AerobaticsScreen)) {
                        client.gui.setScreen(new AerobaticsScreen());
                    }
                }));
    }

    public static void open() {
        HiOreScreenRegistry.open(ID);
    }

    @Override
    protected void init() {
        // Recalculate the integer font scale on monitor and framebuffer changes.
        bindInput();
        if (host != null && host.isMounted()) host.unmount();
        resetTuning.clear();
        var window = Minecraft.getInstance().getWindow();
        int scale = Math.clamp(Math.min((window.getWidth()-24)/608,(window.getHeight()-24)/516),2,5);
        contentOffset = 0;
        host = HiOreHost.mount(this, SceneBuilder.create(608, 516).preferredGuiScale(scale)
                .fitPolicy(FitPolicy.CONTAIN).maxFitScale(1f).fitMargin(12).padding(Space.NONE).gap(Space.NONE).build());
        ((OreSurface) host.scene().root()).setVariant(SurfaceVariant.CARD);
        var source = new Fabric26TextSource();
        var theme = OreTokens.DARK;
        context = new ComponentContext(theme, source, new Fabric26TextMeasurer(source, theme),
                new Fabric26Clipboard(), new Fabric26SoundBridge(), new BindingNames(),
                new Fabric26TimeSource(), null).setResourceProvider(new Fabric26ResourceProvider(theme));
        if (garage!=null) {
            buildGarage();
            return;
        }
        put(new OreIconButton(context, OreIcons.MENU, 12, () -> host.openModSwitcher(ID)), 9, 7, 12, 12);
        label(getTitle().getString(), TypeRole.BODY, 30, 7, 340);
        var tabs = new OreTabs(context, OreTabs.TabPlacement.TOP, List.of(
                OreTabs.Tab.of(new LiteralText(tr("flight_tab"))), OreTabs.Tab.of(new LiteralText(tr("road_tab"))),
                OreTabs.Tab.of(new LiteralText(tr("ship_tab"))), OreTabs.Tab.of(new LiteralText(tr("heli_tab")))));
        tabs.setSizing(OreTabs.TabSizing.EQUAL);
        tabs.select(heli ? 3 : ship ? 2 : road ? 1 : 0);
        tabs.setOnSelect(this::switchPage);
        put(tabs, LEFT, 30, 560, 26);
        put(new OreIconButton(context, OreIcons.CLOSE, 14, this::onClose), 585, 6, 14, 14);
        put(new OreDivider(context, Orientation.HORIZONTAL), 1, 25, 606, 2);
        contentOffset = 32;
        if (road) {
            buildRoad();
            hint=label(tr("road_hint"),TypeRole.LABEL,LEFT,460,560);
            if (roadPage==2) refreshBindings();
            refreshStatus();
            return;
        }
        if (heli) buildHeli(); else if (ship) buildShip(); else buildSwitches();
        put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, 116, 560, 2);
        if (!road && !ship && !heli) buildTuning();
        put(new OreDivider(context, Orientation.VERTICAL), 279, 132, 2, 209);
        buildBindings();
        put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, CAMERA_TOP, 560, 2);
        buildCamera();
        put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, CAMERA_TOP + 92, 560, 2);
        hint = label("", TypeRole.BODY, LEFT, CAMERA_TOP + 105, 560);
        refreshBindings();
        refreshStatus();
    }

    private void switchPage(int next) {
        if (next != (heli ? 3 : ship ? 2 : road ? 1 : 0) && capturing() < 0) Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(next));
    }

    private void shipSwitch(String id, int x, int y, boolean value, java.util.function.Consumer<Boolean> setter) {
        label(tr(id), TypeRole.BODY, x, y+4, 191);
        var toggle = put(new OreToggle(context), x+200, y, 32, 20);
        toggle.setOn(value);
        toggle.setOnChanged(on -> { setter.accept(on); changed(); });
    }

    private void buildHeli() {
        shipSwitch("heli_mode",LEFT,38,settings.heliEnabled,v -> settings.heliEnabled=v);
        shipSwitch("heli_hud",RIGHT,38,settings.heliHud,v -> settings.heliHud=v);
        label(tr("heli_pad"),TypeRole.BODY,LEFT,74,550);
        label(tr("heli_mouse"),TypeRole.BODY,LEFT,94,550);
        label(tr("tuning"),TypeRole.HEADING,LEFT,131,132);
        slider("heli_pitch",settings.heliPitch,Settings.HELI_PITCH,.01,.5,"%.2f°/px",v -> settings.heliPitch=v);
        slider("heli_roll",settings.heliRoll,Settings.HELI_ROLL,.01,.5,"%.2f°/px",v -> settings.heliRoll=v);
        slider("response",settings.heliResponse,.44,.15,.85,"%.2f",v -> settings.heliResponse=v);
        slider("heli_step",settings.heliStep,Settings.HELI_STEP,.005,.05,"%.3f",v -> settings.heliStep=v);
        button(tr("reset_tuning"),158,129,98,() -> {resetTuning.forEach(Runnable::run);changed();});
    }

    private void buildShip() {
        shipSwitch("star_mode",LEFT,38,settings.spaceshipEnabled,v -> settings.spaceshipEnabled=v);
        shipSwitch("star_tether",RIGHT,38,settings.shipTether,v -> settings.shipTether=v);
        shipSwitch("star_level",LEFT,77,settings.shipLevel,v -> settings.shipLevel=v);
        shipSwitch("star_hud",RIGHT,77,settings.shipHud,v -> settings.shipHud=v);
        label(tr("tuning"), TypeRole.HEADING, LEFT, 131, 132);
        slider("sensitivity", settings.shipSensitivity,.15,.01,1,"%.2f°/px", v -> settings.shipSensitivity=v);
        slider("landing_height",settings.landingHeight,10,0,32,"%.0f",v -> settings.landingHeight=Math.round(v));
        button(tr("reset_tuning"),158,129,98,() -> { resetTuning.forEach(Runnable::run); changed(); });
        label("Controlify", TypeRole.HEADING, LEFT, 232, 232);
        for (int i=0;i<5;i++) label(tr("star_pad_"+i),TypeRole.BODY,LEFT,253+i*19,248);
    }

    private static String currentCar() {
        if (!AerobaticsClient.groundAvailable()) return null;
        return dev.flymetothemcoo.api.FlyMeApi.currentGroundStatus().map(s -> s.instanceId()).orElse(null);
    }

    private void roadSection(int next) {
        if (capturing()<0) Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(1,next));
    }

    private void quickSetup(int index) {
        settings.roadAbs=index!=2;
        settings.roadTcs=settings.roadEsc=settings.counterAssist=index==0;
        settings.manualGears=false;
        settings.groundEnabled=true;
        changed();
        roadSection(0);
    }

    private void buildRoad() {
        label(tr("road_enable"), TypeRole.HEADING, LEFT, 35, 510);
        status = label("", TypeRole.LABEL, LEFT, 55, 510);
        var mode = put(new OreToggle(context), 552, 39, 32, 20);
        mode.setOn(settings.groundEnabled);
        mode.setEnabled(AerobaticsClient.groundAvailable());
        mode.setOnChanged(on -> { settings.groundEnabled = on; changed(); });
        var sections=new OreTabs(context,OreTabs.TabPlacement.TOP,List.of(
                OreTabs.Tab.of(new LiteralText(tr("quick"))),OreTabs.Tab.of(new LiteralText(tr("aids"))),
                OreTabs.Tab.of(new LiteralText(tr("road_details")))));
        sections.setSizing(OreTabs.TabSizing.EQUAL);
        sections.select(roadPage);
        sections.setOnSelect(this::roadSection);
        put(sections,LEFT,77,560,26);
        String scope=carId==null ? tr("road_defaults") : tr("road_car",carId.substring(0,Math.min(8,carId.length())));
        label(scope,TypeRole.LABEL,LEFT,435,560);
        if (roadPage==0) {
            label(tr("quick_choose"),TypeRole.HEADING,LEFT,127,560);
            for (int i=0;i<3;i++) {
                int choice=i, y=161+i*48;
                button(tr("drive_"+i),LEFT,y,105,()->quickSetup(choice)).setEnabled(AerobaticsClient.groundAvailable());
                boolean noWheels=AerobaticsClient.groundAvailable() && !dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
                label(tr((noWheels && i<2 ? "drive_basic_":"drive_desc_")+i),TypeRole.BODY,147,y+5,433);
            }
            put(new OreDivider(context,Orientation.HORIZONTAL),LEFT,303,560,2);
            shipSwitch("manual",LEFT,325,settings.manualGears,v->settings.manualGears=v);
            shipSwitch("racing_hud",RIGHT,325,settings.racingHud,v->settings.racingHud=v);
            label(tr("shift_help"),TypeRole.LABEL,LEFT,358,560);
            if(AerobaticsClient.serverEditor()) {
                shipSwitch("linked_editor",LEFT,379,settings.linkedEditor,v->settings.linkedEditor=v);
                label(tr("editor_help"),TypeRole.LABEL,LEFT,408,560);
            } else label(tr("road_edit"),TypeRole.LABEL,LEFT,387,560);
            return;
        }
        if (roadPage==1) {
            boolean wheels=AerobaticsClient.groundAvailable() && dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
            if (wheels) {
                roadOption("abs",125,settings.roadAbs,v->settings.roadAbs=v);
                roadOption("tcs",167,settings.roadTcs,v->settings.roadTcs=v);
            } else label(tr("no_wheels"),TypeRole.BODY,LEFT,145,560);
            roadOption("esc",209,settings.roadEsc,v->settings.roadEsc=v);
            roadOption("counter",251,settings.counterAssist,v->settings.counterAssist=v);
            roadOption("follow",293,settings.driftCamera,v->settings.driftCamera=v);
            roadOption("dynamic",335,settings.dynamicCamera,v->settings.dynamicCamera=v);
            if (wheels) label(tr(dev.mcoo.aerobatics.integration.GroundProvider.wheelsAvailable()
                    ? "wheels_on":"wheels_wait"),TypeRole.LABEL,LEFT,392,560);
            return;
        }
        put(new OreDivider(context, Orientation.VERTICAL),279,132,2,209);
        buildBindings();
        label(tr("stick_curve"),TypeRole.HEADING,LEFT,131,230);
        slider("stick_curve", settings.groundCurve, 0, -1, 1, "%+.2f", v -> settings.groundCurve = v,
                LEFT, 166, 232, resetTuning);
        for (int i=0;i<6;i++) label(tr("pad_road_"+i),TypeRole.LABEL,LEFT,212+i*20,245);
        buildCamera();
    }

    private void buildGarage() {
        label(tr("garage_tune"),TypeRole.HEADING,LEFT,18,400);
        label(garage.name()+"   /   "+carId.substring(0,Math.min(8,carId.length())),TypeRole.BODY,LEFT,44,540);
        put(new OreDivider(context,Orientation.HORIZONTAL),LEFT,68,560,2);
        put(new OreDivider(context,Orientation.VERTICAL),279,92,2,257);
        var base=garage.drive();
        String type=base==null ? "" : base[0]==0 ? "RWD" : base[0]==1 ? "FWD" : "AWD";
        label(tr("drive_tab")+"   "+type,TypeRole.HEADING,RIGHT,125,280);
        if (base==null) label(tr("drive_none"),TypeRole.BODY,RIGHT,172,280);
        else {
            if (base[0]>0 && base[0]<1) driveSlider("front_bias",base[0],settings.frontBias,20,5,95,155,v->settings.frontBias=v);
            else label(tr("drive_fixed"),TypeRole.BODY,RIGHT,172,280);
            driveSlider("power_lock",base[1],settings.powerLock,35,0,100,222,v->settings.powerLock=v);
            driveSlider("coast_lock",base[2],settings.coastLock,35,0,100,289,v->settings.coastLock=v);
        }

        boolean tuneSupported = garage.submit()!=null || AerobaticsClient.groundAvailable()
                && dev.mcoo.aerobatics.integration.GroundProvider.supportsTuning();
        label(tr("road_tune"), TypeRole.HEADING, LEFT, 125, 232);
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
            label(tr(tuneKeys[i]), TypeRole.BODY, LEFT, top, 182);
            OreLabel val = put(new OreLabel(context, new LiteralText(String.format(Locale.ROOT, "%+.0f%%", initial[i] * 100)),
                    TypeRole.LABEL, LabelOverflow.ELLIPSIS, 48, 1, TextAlign.END), LEFT + 184, top + 1, 48, 10);
            OreSlider s = put(new OreSlider(context, SliderMode.CONTINUOUS), LEFT, top + 13, 232, 16);
            s.setValue((float) ((initial[i] + 1.0) / 2.0));
            s.setEnabled(tuneSupported && minB[i]<maxB[i]);
            s.setOnChanged(fraction -> {
                if (syncing[0]) return;
                double next = Math.round((minB[idx]+fraction*(maxB[idx]-minB[idx]))*100.0)/100.0;
                display.accept(link.move(initial, idx, next, minB, maxB));
                pendingSave = 5;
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
            button(tr(presetNames[i]), LEFT + i * 59, 141, 55, () -> applyPreset.accept(preset))
                    .setEnabled(tuneSupported);
        }

        tuneSummary=label("",TypeRole.LABEL,LEFT,371,560);
        display.accept(initial);
        hint=label(tr(garage.submit()==null ? "garage_hint":"server_hint"),TypeRole.BODY,LEFT,407,560);
        button(tr("garage_back"),LEFT,463,128,this::onClose);
        button(tr(garage.submit()==null ? "garage_save":"server_submit"),436,463,148,this::saveGarage);
    }

    private void saveGarage() {
        if (garage.submit()!=null) {
            if (garage.submit().test(settings)) onClose();
            else updateText(hint,tr("submit_failed"));
            return;
        }
        try { AerobaticsClient.saveTune(carId,settings); }
        catch (java.io.IOException ex) {
            updateText(hint,Component.translatable("mcoo_like_jagger.state.save_failed").getString());
            return;
        }
        onClose();
    }

    @Override public void onClose() {
        if (garage!=null && HiOreScreenRegistry.open("flymetothemcoo:garage")) return;
        super.onClose();
    }

    private void driveSlider(String key,float base,double offset,int range,int low,int high,int y,DoubleConsumer set) {
        double stock=base*100.0, min=Math.max(low,stock-range),max=Math.min(high,stock+range);
        slider(key,Math.clamp(stock+offset*range,min,max),stock,min,max,"%.1f%%",
                v->{ set.accept(Math.clamp((v-stock)/range,-1,1)); refreshTuneSummary(); },RIGHT,y,280,resetTuning);
        label(tr(key+"_help"),TypeRole.LABEL,RIGHT,y+38,280);
    }

    private void roadOption(String key,int y,boolean value,java.util.function.Consumer<Boolean> apply) {
        shipSwitch(key,LEFT,y,value,apply);
        label(tr(key+"_help"),TypeRole.LABEL,RIGHT-20,y+5,300);
    }

    private void refreshTuneSummary() {
        if (tuneSummary == null) return;
        boolean supported = garage.submit()!=null || AerobaticsClient.groundAvailable()
                && dev.mcoo.aerobatics.integration.GroundProvider.supportsTuning();
        if (!supported) {
            updateText(tuneSummary, tr("tune_old"));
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

    private void buildSwitches() {
        label(tr("enabled"), TypeRole.HEADING, LEFT, 35, 510);
        status = label("", TypeRole.LABEL, LEFT, 53, 510);
        OreToggle enabled = put(new OreToggle(context), 552, 39, 32, 20);
        enabled.setOn(AerobaticsClient.enabled());
        enabled.setOnChanged(on -> {
            AerobaticsClient.setEnabled(on);
            changed();
        });
        label(tr("assist"), TypeRole.HEADING, LEFT, 73, 510);
        assistStatus = label("", TypeRole.LABEL, LEFT, 91, 510);
        assist = put(new OreToggle(context), 552, 77, 32, 20);
        assist.setOn(settings.assist);
        assist.setOnChanged(on -> {
            settings.assist = on;
            changed();
        });
        // OreToggle disables input but paints the same track in both states.
        put(new OreWidget(context) {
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
        label(tr("tuning"), TypeRole.HEADING, LEFT, 131, 132);
        resetTuning.clear();
        Settings defaults = new Settings();
        slider("sensitivity", settings.sensitivity, defaults.sensitivity, .01, 1, "%.2f°/px", v -> settings.sensitivity = v);
        slider("response", settings.response, defaults.response, .05, .30, "%.2f", v -> settings.response = v);
        slider("damping", settings.damping, defaults.damping, .10, .85, "%.2f", v -> settings.damping = v);
        slider("trim", settings.trim, defaults.trim, -15, 15, "%.1f°", v -> settings.trim = v);
        slider("stick_curve", settings.stickCurve, defaults.stickCurve, -1, 1, "%+.2f", v -> settings.stickCurve = v);
        button(tr("reset_tuning"), 158, 129, 98, () -> {
            resetTuning.forEach(Runnable::run);
            changed();
        });
    }

    private void slider(String title, double initial, double fallback, double min, double max,
                        String format, DoubleConsumer update) {
        slider(title, initial, fallback, min, max, format, update,
                LEFT, 158 + ROW * resetTuning.size(), 232, resetTuning);
    }

    private OreSlider slider(String title, double initial, double fallback, double min, double max,
                             String format, DoubleConsumer update, int x, int top, int width,
                             List<Runnable> resets) {
        label(tr(title), TypeRole.BODY, x, top, width - 70);
        OreLabel value = put(new OreLabel(context, new LiteralText(String.format(Locale.ROOT, format, initial)),
                TypeRole.LABEL, LabelOverflow.ELLIPSIS, 68, 1, TextAlign.END), x + width - 68, top + 1, 68, 10);
        OreSlider slider = put(new OreSlider(context, SliderMode.CONTINUOUS), x, top + 14, width, 16);
        slider.setValue((float) ((initial - min) / (max - min)));
        DoubleConsumer apply = next -> {
            update.accept(next);
            value.setText(new LiteralText(String.format(Locale.ROOT, format, next)));
        };
        resets.add(() -> {
            slider.setValue((float) ((fallback - min) / (max - min)));
            apply.accept(fallback);
        });
        slider.setOnChanged(fraction -> {
            double resolution = max > 1 ? 10.0 : 100.0;
            apply.accept(Math.round((min + fraction * (max - min)) * resolution) / resolution);
            pendingSave = 5; // Coalesce drag events, and flush on screen removal.
        });
        return slider;
    }

    private void buildCamera() {
        boolean supported = road ? AerobaticsClient.groundAvailable() : FlightProvider.supportsCameraOffset();
        var resets = new ArrayList<Runnable>(3);
        label(tr("camera_title"), TypeRole.HEADING, LEFT, CAMERA_TOP + 13, 318);
        button(tr("camera_reset"), 486, CAMERA_TOP + 10, 98, () -> {
            resets.forEach(Runnable::run);
            changed();
        }).setEnabled(supported);
        cameraSlider("camera_right", road ? settings.groundRight : settings.cameraRight, Settings.CAMERA_SIDE_LIMIT,
                LEFT, v -> { if (road) settings.groundRight = v; else settings.cameraRight = v; }, resets, supported);
        cameraSlider("camera_up", road ? settings.groundUp : settings.cameraUp, Settings.CAMERA_SIDE_LIMIT,
                216, v -> { if (road) settings.groundUp = v; else settings.cameraUp = v; }, resets, supported);
        cameraSlider("camera_distance", road ? settings.groundDistance : settings.cameraDistance, Settings.CAMERA_DISTANCE_LIMIT,
                408, v -> { if (road) settings.groundDistance = v; else settings.cameraDistance = v; }, resets, supported);
        if (!road) label(tr(supported ? "camera_hint" : "camera_unavailable"), TypeRole.LABEL, LEFT, CAMERA_TOP + 75, 560);
    }

    private void cameraSlider(String key, double setting, double limit, int x, DoubleConsumer update,
                              List<Runnable> resets, boolean supported) {
        slider(key, setting, 0, -limit, limit, "%+.1f", update, x, CAMERA_TOP + 39, 176, resets).setEnabled(supported);
    }

    private void buildBindings() {
        label(tr("bindings"), TypeRole.HEADING, RIGHT, 131, 170);
        button(tr("reset_keys"), 486, 129, 98, () -> {
            for (KeyMapping mapping : bindings) mapping.setKey(mapping.getDefaultKey());
            saveBindings();
        });
        for (int i = 0; i < bindings.length; i++) {
            int index = i, x = RIGHT + 146 * (i % 2), top = 158 + (road ? 35 : ROW) * (i / 2);
            label(name(bindings[i]), TypeRole.BODY, x, top, 134);
            OreKeybind field = new OreKeybind(context, KeyConflictPolicy.WARN);
            keyFields[i] = put(field, x, top + 13, 134, 19);
            field.setOnChanged(code -> {
                bindings[index].setKey(code == GLFW.GLFW_KEY_DELETE ? InputConstants.UNKNOWN
                        : InputConstants.Type.KEYSYM.getOrCreate(code));
                saveBindings();
            });
        }
    }

    // OreKeybind displays key symbols. Reserve negative codes below UNKNOWN for the
    // native mapping's translated mouse / platform-specific scancode name.
    private final class BindingNames implements IKeybindBridge {
        private final Fabric26KeybindBridge keyboard = new Fabric26KeybindBridge();

        @Override public String displayName(int code) {
            if (code == GLFW.GLFW_KEY_UNKNOWN) return tr("unbound");
            if (code < -1) return bindings[-code - 2].getTranslatedKeyMessage().getString();
            return keyboard.displayName(code);
        }

        @Override public boolean conflicts(int oldCode, int newCode) {
            return keyboard.conflicts(oldCode, newCode);
        }
    }

    private int capturing() {
        for (int i = 0; i < keyFields.length; i++) {
            if (keyFields[i] != null && keyFields[i].isCapturing()) return i;
        }
        return -1;
    }

    private void assignOther(int index, InputConstants.Key key) {
        keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
        bindings[index].setKey(key);
        saveBindings();
    }

    // Deliver navigation keys to the field before the surrounding scene handles them.
    private void bindInput() {
        ScreenKeyboardEvents.allowKeyPress(this).register((screen, event) -> {
            int index = capturing();
            if (index < 0) return true;
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN) {
                assignOther(index, InputConstants.getKey(event));
            } else {
                keyFields[index].keyPressed(event.key(), event.modifiers());
                if (event.key() == GLFW.GLFW_KEY_ESCAPE) refreshBindings();
            }
            return false;
        });
        ScreenMouseEvents.allowMouseClick(this).register((screen, event) -> {
            int index = capturing();
            if (index < 0) return true;
            assignOther(index, InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return false;
        });
    }

    private void saveBindings() {
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        refreshBindings();
    }

    private void refreshBindings() {
        String warning = null;
        for (int i = 0; i < bindings.length; i++) {
            KeyMapping key = bindings[i];
            KeyMapping conflict = conflict(i);
            if (conflict != null && warning == null) warning = tr("conflict", name(key), name(conflict));
            var bound = KeyMappingHelper.getBoundKeyOf(key);
            keyFields[i].setKeyCode(bound.getType() == InputConstants.Type.KEYSYM ? bound.getValue() : -2 - i);
            keyFields[i].setConflict(conflict != null);
        }
        String guidance = tr(heli ? "heli_hint" : ship ? "star_hint" : road ? "road_hint" : FabricLoader.getInstance().isModLoaded("controlify") ? "pad_hint" : "hint");
        showingCaptureHint = capturing() >= 0;
        hint.setText(new LiteralText(showingCaptureHint ? tr("listen") : warning == null ? guidance : warning));
    }

    private KeyMapping conflict(int index) {
        KeyMapping key = bindings[index];
        if (key.isUnbound()) return null;
        var options = Minecraft.getInstance().options;
        for (KeyMapping other : options.keyMappings) {
            if (key == other || !key.same(other)) continue;
            if (heli && key.isDefault() && other.isDefault() && other == options.keyLoadHotbarActivator) continue;
            if(other.getName().startsWith("key.mcoo_like_jagger.") && heli != other.getName().startsWith("key.mcoo_like_jagger.heli_")
                    && !other.getName().endsWith(".toggle") && !other.getName().endsWith(".settings")) continue;
            if (other.getName().startsWith("key.mcoo_like_jagger.") && ship != other.getName().startsWith("key.mcoo_like_jagger.star_")
                    && !other.getName().endsWith(".toggle") && !other.getName().endsWith(".settings")) continue;
            if ((ship || heli) && key.isDefault() && other.isDefault() && (other.getName().startsWith("key.flymetothemcoo.")
                    || other.getCategory() == KeyMapping.Category.MOVEMENT || other == options.keySaveHotbarActivator)) continue;
            if (other.getName().startsWith("key.mcoo_like_jagger.") && road != other.getName().startsWith("key.mcoo_like_jagger.road_")
                    && !other.getName().endsWith(".toggle") && !other.getName().endsWith(".settings")) continue;
            // F3+A, F3+D and F3+S are chords, not single-key bindings.
            if (other.getCategory() == KeyMapping.Category.DEBUG && other != options.keyDebugModifier
                    && other != options.keyDebugOverlay) continue;
            // The default Creative hotbar shortcut is C + a number, not a standalone C action.
            if (index == AerobaticsClient.STRAFE_RIGHT && key.isDefault()
                    && other == options.keySaveHotbarActivator && other.isDefault()) continue;
            // These six flight axes intentionally share the defaults for movement and Fly.
            if (index < 6 && key.isDefault() && other.isDefault()
                    && (other.getName().startsWith("key.flymetothemcoo.")
                    || other.getCategory() == KeyMapping.Category.MOVEMENT)) continue;
            if (index >= AerobaticsClient.STRAFE_LEFT && key.isDefault() && other.isDefault()
                    && other.getName().equals(index == AerobaticsClient.STRAFE_LEFT
                    ? "key.flymetothemcoo.strafe_left" : "key.flymetothemcoo.strafe_right")) continue;
            return other;
        }
        return null;
    }

    private void changed() {
        pendingSave = 0;
        if (road) settings.rememberCar();
        AerobaticsClient.changed();
        refreshStatus();
    }

    private void refreshStatus() {
        if (ship || heli) return;
        if (road) {
            String state=tr(!AerobaticsClient.groundAvailable() ? "road_old" : settings.groundEnabled ? "road_ready" : "road_off");
            boolean wheels=AerobaticsClient.groundAvailable() && dev.mcoo.aerobatics.integration.GroundProvider.supportsWheels();
            if (settings.groundEnabled) state+="   "+(settings.manualGears?"MT":"AT")+(wheels && settings.roadAbs?"  ABS":"")
                    +(wheels && settings.roadTcs?"  TCS":"")+(settings.roadEsc?"  ESC":"")+(settings.counterAssist?"  "+tr("counter"):"");
            updateText(status,state);
            return;
        }
        assist.setEnabled(AerobaticsClient.enabled());
        updateText(status, AerobaticsClient.status());
        updateText(assistStatus, AerobaticsClient.assistStatus());
    }

    private static void updateText(OreLabel label, String value) {
        if (!value.equals(label.lines().getFirst())) label.setText(new LiteralText(value));
    }

    @Override public void tick() {
        super.tick();
        if (garage!=null) return;
        if (road && !java.util.Objects.equals(carId,currentCar())) {
            if (pendingSave>0) changed();
            Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(1,roadPage));
            return;
        }
        if (pendingSave > 0 && --pendingSave == 0) changed();
        int index = capturing();
        if (index >= 0 && !Minecraft.getInstance().isWindowActive()) {
            keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
        }
        if (showingCaptureHint != (capturing() >= 0)) refreshBindings();
        refreshStatus();
    }

    @Override public void removed() {
        if (garage==null && pendingSave > 0) changed();
        int index = capturing();
        if (index >= 0) keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean shouldCloseOnEsc() {
        return capturing() < 0 && !(host.scene().tree().overlayManager().top()
                instanceof OreModSwitcherDrawer drawer && drawer.isOpen());
    }

    private static String name(KeyMapping mapping) {
        return Component.translatable(mapping.getName()).getString();
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(UI + key, args).getString();
    }

    private OreButton button(String text, int x, int y, int width, Runnable action) {
        return put(new OreButton(context, ButtonVariant.SECONDARY, ControlSize.MD, new LiteralText(text), action),
                x, y, width, 20);
    }

    private OreLabel label(String text, TypeRole role, int x, int y, int width) {
        return put(new OreLabel(context, new LiteralText(text), role, LabelOverflow.ELLIPSIS, width),
                x, y, width, role.lineHeight());
    }

    private <T extends OreWidget> T put(T widget, int x, int y, int width, int height) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE).left(x).top(y + contentOffset).width(width).height(height);
        host.scene().root().addChild(widget);
        return widget;
    }
}

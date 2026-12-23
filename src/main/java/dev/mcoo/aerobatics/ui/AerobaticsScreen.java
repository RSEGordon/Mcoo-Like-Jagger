package dev.mcoo.aerobatics.ui;

import dev.hiore.adapter262.Fabric26Clipboard;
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
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreDivider;
import dev.hiore.components.OreIconButton;
import dev.hiore.components.OreIcons;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModSwitcherDrawer;
import dev.hiore.components.OreSlider;
import dev.hiore.components.OreSurface;
import dev.hiore.components.OreTabs;
import dev.hiore.components.OreToggle;
import dev.hiore.components.OreWidget;
import dev.hiore.components.Orientation;
import dev.hiore.components.SliderMode;
import dev.hiore.components.SurfaceVariant;
import dev.hiore.components.TextAlign;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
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
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A single local settings screen, reachable from either the HiOre drawer or a key mapping. */
public final class AerobaticsScreen extends Screen {
    private static final String ID = AerobaticsClient.MOD_ID + ":settings";
    private static final String UI = AerobaticsClient.MOD_ID + ".ui.";
    static final int LEFT = 24, RIGHT = 304, ROW = 38;
    private static final int CAMERA_TOP = 354;
    record Selection(String id,String name,double[] min,double[] max,float[] drive,
                     Settings draft, java.util.function.Predicate<Settings> submit,
                     dev.mcoo.aerobatics.config.WorkshopDraft workshop) {}
    public static void registerPreviewEditor() {
        dev.mcoo.aerobatics.integration.PreviewApi.register(()->AerobaticsClient.settings().groundEnabled,
                (id,name,min,max,drive)->Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(
                        new Selection(id,name,min,max,drive,AerobaticsClient.settings().draft(id),null,null))));
    }
    private final Selection garage;
    private final Settings settings;
    private final boolean road;
    enum Page { FLIGHT, GROUND, SHIP, HELI }
    enum RoadPage { QUICK, AIDS, DETAILS }
    private final Page page;
    private final RoadPage roadPage;
    private final String carId;
    private final BindingEditor editor;
    private Runnable refreshStatus = () -> {};
    private HiOreHost host;
    private ComponentContext context;
    private int pendingSave;
    private int contentOffset;

    private AerobaticsScreen() {
        this(AerobaticsClient.driving() ? Page.GROUND : AerobaticsClient.spaceshipPiloting() ? Page.SHIP
                : AerobaticsClient.helicopter() ? Page.HELI : Page.FLIGHT, RoadPage.QUICK, null);
    }

    AerobaticsScreen(Selection selection) { this(Page.GROUND, RoadPage.QUICK, selection); }

    private AerobaticsScreen(Page page, RoadPage roadPage, Selection selection) {
        super(Component.literal(selection==null ? "Mcoo Like Jagger" : tr("garage_tune")));
        garage=selection;
        settings=garage==null ? AerobaticsClient.settings() : garage.draft();
        this.page = page;
        road = page == Page.GROUND;
        this.roadPage = roadPage;
        carId = garage!=null ? garage.id() : road ? currentCar() : null;
        if (road && garage==null) settings.selectCar(carId);
        editor = new BindingEditor(this, page);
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
        editor.bindInput();
        if (host != null && host.isMounted()) host.unmount();
        refreshStatus = () -> {};
        var window = Minecraft.getInstance().getWindow();
        int scale = Math.clamp(Math.min((window.getWidth()-24)/608,(window.getHeight()-24)/516),2,5);
        contentOffset = 0;
        host = HiOreHost.mount(this, SceneBuilder.create(608, 516).preferredGuiScale(scale)
                .fitPolicy(FitPolicy.CONTAIN).maxFitScale(1f).fitMargin(12).padding(Space.NONE).gap(Space.NONE).build());
        ((OreSurface) host.scene().root()).setVariant(SurfaceVariant.CARD);
        var source = new Fabric26TextSource();
        var theme = OreTokens.DARK;
        context = new ComponentContext(theme, source, new Fabric26TextMeasurer(source, theme),
                new Fabric26Clipboard(), new Fabric26SoundBridge(), editor.new BindingNames(),
                new Fabric26TimeSource(), null).setResourceProvider(new Fabric26ResourceProvider(theme));
        if (garage!=null) {
            new GaragePage(this, context, garage).build();
            return;
        }
        put(new OreIconButton(context, OreIcons.MENU, 12, () -> host.openModSwitcher(ID)), 9, 7, 12, 12);
        label(getTitle().getString(), TypeRole.BODY, 30, 7, 340);
        var tabs = new OreTabs(context, OreTabs.TabPlacement.TOP, List.of(
                OreTabs.Tab.of(new LiteralText(tr("flight_tab"))), OreTabs.Tab.of(new LiteralText(tr("road_tab"))),
                OreTabs.Tab.of(new LiteralText(tr("ship_tab"))), OreTabs.Tab.of(new LiteralText(tr("heli_tab")))));
        tabs.setSizing(OreTabs.TabSizing.EQUAL);
        tabs.select(page.ordinal());
        tabs.setOnSelect(this::switchPage);
        put(tabs, LEFT, 30, 560, 26);
        put(new OreIconButton(context, OreIcons.CLOSE, 14, this::onClose), 585, 6, 14, 14);
        put(new OreDivider(context, Orientation.HORIZONTAL), 1, 25, 606, 2);
        contentOffset = 32;
        if (road) {
            var ground = new GroundPage(this, context, settings);
            ground.build(roadPage, carId, editor);
            refreshStatus = ground::refreshStatus;
            var hint=label(tr("road_hint"),TypeRole.LABEL,LEFT,460,560);
            if (roadPage == RoadPage.DETAILS) editor.showHint(hint);
            refreshStatus.run();
            return;
        }
        var flight = new FlightPage(this, context, settings);
        flight.build(page);
        refreshStatus = flight::refreshStatus;
        put(new OreDivider(context, Orientation.VERTICAL), 279, 132, 2, 209);
        editor.build(context);
        put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, CAMERA_TOP, 560, 2);
        buildCamera();
        put(new OreDivider(context, Orientation.HORIZONTAL), LEFT, CAMERA_TOP + 92, 560, 2);
        var hint = label("", TypeRole.BODY, LEFT, CAMERA_TOP + 105, 560);
        editor.showHint(hint);
        refreshStatus.run();
    }

    private void switchPage(int next) {
        if (next == page.ordinal() || editor.capturing() >= 0) return;
        Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(Page.values()[next], RoadPage.QUICK, null));
    }

    void toggle(String id, int x, int y, boolean value, java.util.function.Consumer<Boolean> setter) {
        label(tr(id), TypeRole.BODY, x, y+4, 191);
        var toggle = put(new OreToggle(context), x+200, y, 32, 20);
        toggle.setOn(value);
        toggle.setOnChanged(on -> { setter.accept(on); changed(); });
    }

    private static String currentCar() {
        if (!AerobaticsClient.groundAvailable()) return null;
        return dev.flymetothemcoo.api.FlyMeApi.currentGroundStatus().map(s -> s.instanceId()).orElse(null);
    }

    void roadSection(int next) {
        if (editor.capturing() >= 0) return;
        Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(Page.GROUND, RoadPage.values()[next], null));
    }

    @Override public void onClose() {
        if (garage!=null && HiOreScreenRegistry.open("flymetothemcoo:garage")) return;
        super.onClose();
    }

    OreSlider slider(String title, double initial, double fallback, double min, double max,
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
            if (garage == null) pendingSave = 5; // Coalesce drag events, and flush on screen removal.
        });
        return slider;
    }

    void buildCamera() {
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

    void changed() {
        pendingSave = 0;
        if (road) settings.rememberCar();
        AerobaticsClient.changed();
        refreshStatus.run();
    }

    static void updateText(OreLabel label, String value) {
        if (!value.equals(label.lines().getFirst())) label.setText(new LiteralText(value));
    }

    @Override public void tick() {
        super.tick();
        if (garage!=null) return;
        if (road && !java.util.Objects.equals(carId,currentCar())) {
            if (pendingSave>0) changed();
            Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(Page.GROUND, roadPage, null));
            return;
        }
        if (pendingSave > 0 && --pendingSave == 0) changed();
        editor.tick();
        refreshStatus.run();
    }

    @Override public void removed() {
        if (garage==null && pendingSave > 0) changed();
        editor.cancel();
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean shouldCloseOnEsc() {
        return editor.capturing() < 0 && !(host.scene().tree().overlayManager().top()
                instanceof OreModSwitcherDrawer drawer && drawer.isOpen());
    }

    static String tr(String key, Object... args) {
        return Component.translatable(UI + key, args).getString();
    }

    OreButton button(String text, int x, int y, int width, Runnable action) {
        return put(new OreButton(context, ButtonVariant.SECONDARY, ControlSize.MD, new LiteralText(text), action),
                x, y, width, 20);
    }

    OreLabel label(String text, TypeRole role, int x, int y, int width) {
        return put(new OreLabel(context, new LiteralText(text), role, LabelOverflow.ELLIPSIS, width),
                x, y, width, role.lineHeight());
    }

    <T extends OreWidget> T put(T widget, int x, int y, int width, int height) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE).left(x).top(y + contentOffset).width(width).height(height);
        host.scene().root().addChild(widget);
        return widget;
    }
}

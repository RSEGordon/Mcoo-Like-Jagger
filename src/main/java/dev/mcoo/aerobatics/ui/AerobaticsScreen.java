package dev.mcoo.aerobatics.ui;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.hiore.adapter262.Fabric26Clipboard;
import dev.hiore.adapter262.Fabric26KeybindBridge;
import dev.hiore.adapter262.Fabric26ResourceProvider;
import dev.hiore.adapter262.Fabric26SoundBridge;
import dev.hiore.adapter262.Fabric26TextMeasurer;
import dev.hiore.adapter262.Fabric26TextSource;
import dev.hiore.adapter262.Fabric26TimeSource;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.adapter262.HiOreModHubScreen;
import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.hiore.adapter262.OreGuiScale;
import dev.hiore.api.FitPolicy;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.LiteralText;
import dev.hiore.components.IconRegistry;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.components.OreIcon;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModSwitcherDrawer;
import dev.hiore.components.OreWidget;
import dev.hiore.components.TextAlign;
import dev.hiore.components.platform.IInputEvent;
import dev.hiore.components.platform.InputEvent;
import dev.hiore.components.platform.TextMetrics;
import dev.hiore.components.scene.SceneBuilder;
import dev.hiore.core.geom.Insets;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.Space;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.config.WorkshopDraft;
import dev.mcoo.aerobatics.ui.generated.ControlPanelAotScene;
import dev.mcoo.aerobatics.ui.VisionDynamics.Role;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.joml.Vector2f;

/** One HiOre host per screen, with a shared set of controls for the HUD and classic layout. */
public final class AerobaticsScreen extends Screen implements VisionSurface.Host {
    private static final String ID = AerobaticsClient.MOD_ID + ":settings";
    private static final String UI = AerobaticsClient.MOD_ID + ".ui.";
    private static final int WIDTH = 768, HEIGHT = 464;
    private static final String VERSION = FabricLoader.getInstance().getModContainer(AerobaticsClient.MOD_ID)
            .orElseThrow().getMetadata().getVersion().getFriendlyString().split("\\+")[0];

    record Selection(String id, String name, double[] min, double[] max, float[] drive,
                     Settings draft, Predicate<Settings> submit, WorkshopDraft workshop) {}

    public static void registerPreviewEditor() {
        dev.mcoo.aerobatics.integration.PreviewApi.register(() -> AerobaticsClient.settings().groundEnabled,
                (id, name, min, max, drive) -> Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(
                        new Selection(id, name, min, max, drive, AerobaticsClient.settings().draft(id), null, null))));
    }

    enum Page {
        FLIGHT("flight"), GROUND("road"), SHIP("ship"), HELI("heli");
        final String key;
        Page(String key) { this.key = key; }
    }
    enum Section {
        CONTROL("control"), AIDS("aids"), BINDINGS("input"), CAMERA("camera");
        final String key;
        Section(String key) { this.key = key; }
    }

    private final Selection garage;
    private final Screen parent;
    private final Settings settings;
    private Page page;
    private Section section = Section.CONTROL;
    private final EnumSet<Section> floating = EnumSet.noneOf(Section.class);
    private boolean aboutOpen;
    private String carId;
    private BindingEditor editor;
    private HiOreHost host;
    private OreWidget layout;
    private final VisionSurface surface = new VisionSurface();
    private VisionMotion stage;
    private VisionLayout hud;
    private boolean classic;
    private boolean switchTheme;
    private Runnable restoreFont;
    private Runnable refreshStatus = () -> {};
    private OreLabel saved;
    private int pendingSave;

    static Page initialPage() {
        // Opening the hub suspends inputs. The pilot's actual vehicle remains available.
        var player = Minecraft.getInstance().player;
        if (player == null || !player.isPassenger()) return Page.FLIGHT;
        if (currentCar() != null) return Page.GROUND;
        return switch (FlyMeApi.currentVehicleAttitude().filter(VehicleAttitude::localPlayerPiloting)
                .map(VehicleAttitude::flightProfile).orElse("")) {
            case Settings.SPACESHIP -> Page.SHIP;
            case "HELICOPTER" -> Page.HELI;
            default -> Page.FLIGHT;
        };
    }

    private static String currentCar() {
        if (Minecraft.getInstance().player == null || !AerobaticsClient.groundAvailable()) return null;
        return FlyMeApi.currentGroundStatus().map(s -> s.instanceId()).orElse(null);
    }

    AerobaticsScreen(Selection selection) { this(Page.GROUND, selection, null); }

    private AerobaticsScreen(Page page, Selection selection, Screen parent) {
        super(Component.literal(selection == null ? "Mcoo Like Jagger" : tr("garage_tune")));
        this.parent = parent;
        garage = selection;
        settings = garage == null ? AerobaticsClient.settings() : garage.draft();
        this.page = page;
    }

    public static void register() {
        Runnable open = () -> {
            Minecraft client = Minecraft.getInstance();
            Screen current = client.gui.screen();
            if (!(current instanceof AerobaticsScreen)) {
                client.gui.setScreen(new AerobaticsScreen(initialPage(), null, HiOreHub.parent(current)));
            }
        };
        HiOreHub.register(open);
        HiOreScreenRegistry.register(new HiOreScreenRegistry.Entry(ID, new LiteralText("Mcoo Like Jagger"),
                HiOreHub.LOGO, null, 110, () -> true, open));
    }

    public static void open() { HiOreScreenRegistry.open(ID); }

    @Override protected void init() {
        if (editor != null) editor.cancel();
        if (restoreFont == null) restoreFont = HiOreHub.useFont();
        if (host != null && host.isMounted()) host.unmount();
        surface.close();
        layout = null;
        stage = null;
        classic = AerobaticsClient.settings().classicPanel;
        hud = !classic && garage == null ? VisionLayout.fit(minecraft.getWindow()) : null;
        if (hud != null) {
            host = HiOreHost.mount(this, SceneBuilder.create(hud.width(), hud.height()).theme(Panel.VISION)
                    .preferredGuiScale(hud.scale()).fitPolicy(FitPolicy.CONTAIN)
                    .minFitScale(.1f).maxFitScale(1).fitMargin(4)
                    .padding(Space.NONE).gap(Space.NONE).build().withTransparentRoot());
        } else {
            mountForm();
        }
        rebuild();
        if (garage == null) BindingEditor.bindInput(this, () -> editor);
    }

    private void mountForm() {
        // HiOre renders HD glyphs at a minimum of 1 physical pixel per design
        // unit. Spend the outer margin first on small windows (e.g. 854 x 480).
        int scale = OreGuiScale.scale();
        int margin = Math.clamp(Math.min(OreGuiScale.width() * scale - WIDTH,
                OreGuiScale.height() * scale - HEIGHT) / (2 * scale), 0, 12);
        host = HiOreHost.mount(this, SceneBuilder.create(WIDTH, HEIGHT).theme(classic ? Panel.THEME : Panel.VISION)
                .fitPolicy(FitPolicy.CONTAIN).maxFitScale(16).fitMargin(margin)
                .padding(Space.NONE).gap(Space.NONE).build().withTransparentRoot());
    }

    @Override public boolean hasVisionSurface() { return surface.active(); }
    public Vector2f projected(float x, float y) { return surface.projected(x,y); }
    public boolean exiting() { return stage != null && stage.closing(); }

    public IInputEvent adjustPointer(IInputEvent event) {
        if (stage == null) return event;
        stage.input(event.kind());
        return switch (event.kind()) {
            case POINTER_MOVE, POINTER_DOWN, POINTER_UP, WHEEL -> {
                var p = surface.pointer(event.x(), event.y(), hud.scale());
                yield p == null ? event : new InputEvent(event.kind(), p.x, p.y, event.code(),
                        event.modifiers(), event.character());
            }
            default -> event;
        };
    }

    @Override protected void extractBlurredBackground(GuiGraphicsExtractor graphics) {
        if (classic || minecraft.level == null) super.extractBlurredBackground(graphics);
    }

    @Override protected void extractMenuBackground(GuiGraphicsExtractor graphics) {
        if (classic) super.extractMenuBackground(graphics);
        else if (minecraft.level == null || surface.fallbackBackdrop()
                || host != null && host.scene().tree().overlayManager().top() != null) {
            graphics.fill(0, 0, width, height, 0x91000000);
        }
    }

    private ComponentContext newContext() {
        var source = new Fabric26TextSource();
        var theme = classic ? Panel.THEME : Panel.VISION;
        var metrics = new Fabric26TextMeasurer(source, theme);
        return new ComponentContext(theme, source, (text, role, width) -> {
            var m = metrics.measure(text, role, width > 2 ? width - 2 : width);
            // HiOre measures at the integer GUI scale, but clips at the actual
            // fractional fit scale. Leave a small inset on right-aligned text.
            if (width > 0 || m.width() == 0) return m;
            return new TextMetrics(m.width() + 2, m.height(), m.glyphHeight(), m.inkTop(), m.inkHeight(), m.lines());
        },
                new Fabric26Clipboard(), new Fabric26SoundBridge(), editor == null ? new Fabric26KeybindBridge() : editor.new BindingNames(),
                new Fabric26TimeSource(), null).setResourceProvider(new Fabric26ResourceProvider(theme));
    }

    void rebuild() {
        if (pendingSave > 0) changed();
        if (editor != null) editor.cancel();
        refreshStatus = () -> {};
        if (garage == null && page == Page.GROUND) {
            carId = currentCar();
            settings.selectCar(carId);
        }
        editor = garage == null ? new BindingEditor(page) : null;
        var context = newContext();
        var root = host.scene().root();
        host.scene().tree().clearFocus();
        if (layout != null) root.removeChild(layout);
        if (hud == null && layout == null) root.addChild(Panel.backdrop(context, WIDTH, HEIGHT));
        layout = hud == null ? buildForm(context) : buildHud(context);
        root.addChild(layout);
        host.scene().layout(new Rect2f(0, 0, hud == null ? WIDTH : hud.width(), hud == null ? HEIGHT : hud.height()));
        refreshStatus.run();
    }

    private OreWidget buildForm(ComponentContext context) {
        Panel brand = new Panel(context, 136, 60);
        Panel navigation = new Panel(context, 136, garage == null ? 232 : 204);
        Panel links = new Panel(context, 136, 76);
        Panel header = new Panel(context, 576, 44);
        Panel tabs = new Panel(context, 576, aboutOpen ? 16 : 28);
        Panel body = new Panel(context, 576, aboutOpen ? 310 : 298);
        Panel footer = new Panel(context, 576, 26);
        brand.put(new OreIcon(context, HiOreHub.LOGO, 38), 4, 9, 38, 38);
        brand.label("Mcoo Like Jagger", TypeRole.BODY, 49, 15, 87);
        brand.label("v" + VERSION, TypeRole.LABEL, 49, 32, 87);
        brand.rule(4, 59, 128);
        new NavItem(header, "close", "close", "", false, this::exitSettings, 548, 6, 28, 28);
        if (garage != null) {
            new GaragePage(this, garage).build(navigation, links, header, tabs, body, footer);
        } else {
            buildNavigation(navigation, links, header, tabs);
            footer.rule(0, 0, 576);
            saved = footer.label("", TypeRole.LABEL, 432, 6, 144, 1, TextAlign.END);
            refreshSaved();
            navigation.button(tr("hud_style"), 4, 205, 65, () -> switchTheme = true);
            new NavItem(navigation, "about", null, tr("about"), aboutOpen, this::toggleAbout, 71, 205, 62, 22);
            if (aboutOpen) {
                var card = body.put(new Panel(context, 334, 310), 121, 0, 334, 310);
                AboutPage.build(card, VERSION);
            } else {
                refreshStatus = populate(body, footer.note("", 0, 6, 421, 2), section);
            }
        }
        var model = new ControlPanelAotScene()
                .slot("brand", ctx -> brand).slot("navigation", ctx -> navigation)
                .slot("spacer", ctx -> {
                    var spacer = new Panel(ctx, 136, 0);
                    spacer.style().flexGrow(1);
                    return spacer;
                }).slot("links", ctx -> links)
                .slot("header", ctx -> header).slot("sections", ctx -> tabs)
                .slot("content", ctx -> body).slot("footer", ctx -> footer).scene();
        var form = model.withTransparentRoot().instantiate(context).root();
        form.style().width(WIDTH).height(HEIGHT).padding(new Insets(0, 0, 0, 0)).gap(0);
        return form;
    }

    private Runnable populate(Panel body, OreLabel hint, Section target) {
        switch (target) {
            case CONTROL, AIDS -> {
                if (page == Page.GROUND) {
                    return new GroundPage(this, settings).build(body, hint, target, carId);
                }
                return new FlightPage(this, settings).build(body, hint, page);
            }
            case BINDINGS -> editor.build(body, hint);
            case CAMERA -> new CameraPage(this, settings).build(body, hint, page);
        }
        return () -> {};
    }

    private void toggleAbout() {
        if (editor.capturing() >= 0) return;
        aboutOpen = !aboutOpen;
        rebuild();
        if (aboutOpen && stage != null) stage.bringToFront(Role.ABOUT, null);
    }

    private void popOut() {
        if (editor.capturing() >= 0) return;
        floating.add(section);
        rebuild();
        stage.bringToFront(Role.TOOL, section);
    }

    private void returnTool(Section tool, boolean select) {
        if (editor.capturing() >= 0) return;
        floating.remove(tool);
        if (select) section = tool;
        rebuild();
        if (select) stage.bringToFront(Role.MAIN, null);
    }

    private void resetHud() {
        if (!floating.isEmpty()) {
            floating.clear();
            rebuild();
        }
        stage.reset();
    }

    private VisionMotion buildHud(ComponentContext context) {
        var next = new VisionMotion(context, hud, surface);
        var rail = new Panel(context, VisionLayout.RAIL, VisionLayout.SIDE_H);
        var navigation = rail.put(new Panel(context, 136, 204), 12, 78, 136, 204);
        var links = rail.put(new Panel(context, 136, 76), 12, 354, 136, 76);
        rail.put(new OreIcon(context, HiOreHub.LOGO, 32), 16, 12, 32, 32);
        rail.put(new OreWidget(context) {
            @Override public void renderBackground(IRenderContext g) {
                g.submitSvg(IconRegistry.getSvg(HiOreHub.WORDMARK), bounds(), Panel.ICE);
            }
        }, 54, 22, 90, 12);
        rail.label("v" + VERSION, TypeRole.LABEL, 17, 48, 79);
        new NavItem(rail, "about", null, tr("about"), aboutOpen, this::toggleAbout, 96, 43, 54, 20);
        rail.put(new HeadingTape(context, next), 16, 294, 128, 46);
        rail.rule(16, 68, 128);
        var main = new Panel(context, VisionLayout.MAIN, VisionLayout.SIDE_H);
        var header = main.put(new Panel(context, 320, 52), 20, 12, 320, 52);
        var top = new Panel(context, hud.barWidth(), VisionLayout.BAR);
        buildNavigation(navigation, links, header, top);
        var bottom = new Panel(context, top.width, top.height);
        bottom.button(tr("classic_style"), 10, 10, 58, () -> switchTheme = true);
        bottom.button(tr("reset_layout"), 74, 10, 84, this::resetHud);
        saved = bottom.label("", TypeRole.LABEL, 164, 15, bottom.width-236, 1, TextAlign.CENTER);
        refreshSaved();
        bottom.button(tr("done"), bottom.width-66, 10, 56, this::exitSettings)
                .setVariant(dev.hiore.theme.ButtonVariant.PRIMARY);
        var aux = new Panel(context, section == Section.CAMERA ? hud.barWidth() : VisionLayout.AUX,
                VisionLayout.AUX_H);
        aux.put(new OreIcon(context, HiOreHub.key("scope"), 14), 16, 9, 14, 14);
        aux.label(tr(switch (section) {
            case CONTROL -> switch (page) {
                case GROUND -> "driving_options";
                case SHIP -> "flight_guide";
                default -> "assist_response";
            };
            case AIDS -> "steering_response";
            case BINDINGS -> "input_guide";
            case CAMERA -> "camera";
        }), TypeRole.BODY, 38, 10, aux.width - 80);
        next.place(aux, hud.centerX()-aux.width/2, (hud.height()-aux.height)/2, Role.AUX);
        // Each section owns exactly one live set of inputs, even while its tab is selected.
        if (!floating.contains(section)) {
            main.rule(22, 380, 314);
            bindSection(context, section, main, aux, false);
            next.place(main, hud.mainX(), hud.sideY(), Role.MAIN);
        }
        // Keep the current tool beside its graph. Other tools share the middle
        // column so that the new page's settings remain accessible on the right.
        int stacked = floating.size() - (floating.contains(section) ? 1 : 0);
        int cascade = 0;
        for (var tool : floating) {
            var panel = new Panel(context, VisionLayout.MAIN, 352);
            var back = new NavItem(panel, "dock-" + tool.key, "dock", "", false,
                    () -> returnTool(tool, true), panel.width-84, 7, 24, 24);
            var close = new NavItem(panel, "close-" + tool.key, "close", "", false,
                    () -> returnTool(tool, false), panel.width-32, 7, 24, 24);
            String title = tr(page.key + "_title") + "  /  " + tabTitle(tool);
            var caption = panel.label(title, TypeRole.BODY, 18, 13, panel.width-106);
            bindSection(context, tool, panel, tool == section ? aux : null, true);
            addRefresh(() -> updateText(caption, back.highlighted() ? tr("dock") : close.highlighted() ? tr("close") : title));
            int x = tool == section ? hud.centerX() + (aux.width+1)/2 + 16
                    : hud.centerX() - panel.width/2 + (2*cascade++ - stacked + 1)*14;
            next.place(panel, x, (hud.height()-panel.height)/2,
                    Role.TOOL, tool, () -> returnTool(tool,true));
        }
        if (aboutOpen) {
            var about = new Panel(context, 366, 354);
            about.label(tr("about"), TypeRole.BODY, 20, 13, 255);
            new NavItem(about, "about-close", "close", "", false, this::toggleAbout, 332, 7, 24, 24);
            AboutPage.build(about.put(new Panel(context,334,310),16,32,334,310), VERSION);
            next.place(about, hud.centerX()-about.width/2, (hud.height()-about.height)/2, Role.ABOUT);
        }
        next.place(rail, hud.edge(), hud.sideY(), Role.RAIL);
        next.place(top, hud.centerX()-top.width/2, hud.sideY(), Role.TOP);
        next.place(bottom, hud.centerX()-bottom.width/2, hud.sideY()+main.height-bottom.height, Role.BOTTOM);
        next.inherit(stage);
        stage = next;
        return next;
    }

    private void addRefresh(Runnable next) {
        var previous = refreshStatus;
        refreshStatus = () -> { previous.run(); next.run(); };
    }

    private void bindSection(ComponentContext context, Section target, Panel primary, Panel aux, boolean detached) {
        var body = new Panel(context, 576, 298);
        var hint = primary.note("", 22, detached ? 335 : 395, 314, detached ? 1 : 3);
        addRefresh(populate(body, hint, target));
        for (var child : List.copyOf(body.children())) {
            var card = (Panel)child;
            boolean left = card.style().insetLeft() == 0;
            var owner = left ? primary : aux;
            if (owner == null) continue;
            int top = left ? (detached ? 35 : 66) : 32;
            int y = Math.round(card.style().insetTop()) + top;
            body.removeChild(card);
            owner.put(card, (owner.width-card.width)/2, y, card.width, card.height);
        }
    }

    private String tabTitle(Section target) {
        String label = target == Section.CONTROL && page == Page.GROUND ? "quick" : target.key;
        return tr(hud != null && page == Page.GROUND ? "short_" + label : label);
    }

    int previewWidth() { return hud == null ? 248 : hud.barWidth()-24; }

    private void buildNavigation(Panel navigation, Panel links, Panel header, Panel tabs) {
        navigation.label(tr("vehicles"), TypeRole.LABEL, 10, 5, 120);
        for (Page target : Page.values()) {
            new NavItem(navigation, target.key, target.key, tr(target.key + "_tab"), target == page, () -> {
                if (editor.capturing() >= 0) return;
                if (target == page) {
                    if (aboutOpen) toggleAbout();
                    return;
                }
                if (pendingSave > 0) changed();
                // The field bindings and per-car draft belong to this vehicle.
                floating.clear();
                aboutOpen = false;
                page = target;
                section = Section.CONTROL;
                rebuild();
            }, 0, 25 + target.ordinal() * 42, 136, 36);
        }
        Runnable openHub = () -> {
            var mc = Minecraft.getInstance();
            HiOreModHubScreen.open(mc.level == null ? new TitleScreen() : null);
        };
        if (hud == null) {
            NavItem.shortcuts(links, "switch", () -> host.openModSwitcher(ID), "hub", openHub);
            if (aboutOpen) {
                header.label(tr("about"), TypeRole.TITLE, 0, 10, 400);
                new NavItem(header, "about-close", null, tr("back"), false, this::toggleAbout, 464, 6, 78, 28);
                return;
            }
        } else {
            NavItem.shortcuts(links, "hub", openHub, "close", this::exitSettings);
        }
        header.label(tr(page.key + "_title"), TypeRole.TITLE, 0, 1, hud == null ? 350 : 126);
        String intro = tr(page.key + "_intro");
        var description = header.label(intro, TypeRole.LABEL, 0, 30, hud == null ? 362 : 316);
        if (hud != null && !floating.contains(section)) {
            var pop = new NavItem(header, "popout", "expand", "", false, this::popOut, 280, 0, 24, 23);
            addRefresh(() -> updateText(description, pop.highlighted() ? tr("popout") : intro));
        }
        boolean enabled = switch (page) {
            case FLIGHT -> settings.enabled;
            case GROUND -> settings.groundEnabled;
            case SHIP -> settings.spaceshipEnabled;
            case HELI -> settings.heliEnabled;
        };
        // The visible page owns its toggle even when another vehicle is being piloted.
        var mode = header.toggle(tr(page.key + "_mode"), hud == null ? 393 : 129, hud == null ? 10 : 1, 142, enabled, on -> {
            switch (page) {
                case FLIGHT -> settings.enabled = on;
                case GROUND -> settings.groundEnabled = on;
                case SHIP -> settings.spaceshipEnabled = on;
                case HELI -> settings.heliEnabled = on;
            }
            changed();
            if (page == Page.GROUND && (section == Section.CONTROL || floating.contains(Section.CONTROL))) rebuild();
        }, TextAlign.END);
        mode.setEnabled(page != Page.GROUND || AerobaticsClient.groundAvailable());
        if (hud == null) tabs.rule(0, 27, 576);
        int count = page == Page.GROUND ? 4 : 3;
        int cell = (tabs.width-12)/count;
        int x = hud == null ? 0 : (tabs.width - cell*count)/2;
        for (Section target : Section.values()) {
            if (target == Section.AIDS && page != Page.GROUND) continue;
            var tab = new NavItem(tabs, target.key, null, tabTitle(target), target == section, () -> {
                if (editor.capturing() >= 0) return;
                if (target != section || aboutOpen) {
                    aboutOpen = false;
                    section = target;
                    rebuild();
                }
                if (floating.contains(target)) stage.bringToFront(Role.TOOL, target);
            }, x, hud == null ? 0 : 7, hud == null ? 0 : cell-2, 28);
            x += hud == null ? Math.round(tab.style().width()) + 13 : cell;
        }
    }

    void scheduleSave() { pendingSave = 5; }

    void changed() {
        pendingSave = 0;
        if (page == Page.GROUND) settings.rememberCar();
        AerobaticsClient.changed();
        refreshSaved();
        refreshStatus.run();
    }

    private void refreshSaved() {
        boolean failed = AerobaticsClient.saveFailed();
        saved.setColorOverride(failed ? ColorRole.TOAST_ERROR_ACCENT : ColorRole.TOAST_SUCCESS_ACCENT);
        updateText(saved, failed ? Component.translatable("mcoo_like_jagger.state.save_failed").getString()
                : tr(pendingSave > 0 ? "saving" : "autosave"));
    }

    static void updateText(OreLabel label, String value) {
        var lines = label.lines();
        if (lines.size() == 1 && value.equals(lines.getFirst())) return;
        if (lines.size() > 1 && (value.equals(String.join("", lines)) || value.equals(String.join(" ", lines)))) return;
        label.setText(new LiteralText(value));
    }

    @Override public void tick() {
        super.tick();
        if (exiting()) {
            if (stage.finished() && minecraft.gui.screen() == this) minecraft.gui.setScreen(parent);
            return;
        }
        if (switchTheme) {
            switchTheme = false;
            settings.classicPanel = !classic;
            // A style-only change must not create a tuning override for a mounted car.
            if (pendingSave > 0) changed();
            else AerobaticsClient.changed();
            var replacement = new AerobaticsScreen(page, null, parent);
            replacement.section = section;
            minecraft.gui.setScreen(replacement);
            return;
        }
        if (garage != null) return;
        if (page == Page.GROUND && !Objects.equals(carId, currentCar())) {
            rebuild();
            return;
        }
        if (pendingSave > 0) {
            if (--pendingSave == 0) changed();
            else refreshSaved();
        }
        editor.tick();
        refreshStatus.run();
    }

    @Override public void onClose() {
        if (aboutOpen) {
            toggleAbout();
            return;
        }
        exitSettings();
    }

    private void exitSettings() {
        if (garage != null && HiOreScreenRegistry.open("flymetothemcoo:garage")) return;
        if (stage == null || !stage.beginExit()) Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override public void removed() {
        if (pendingSave > 0) changed();
        if (editor != null) editor.cancel();
        if (restoreFont != null) {
            restoreFont.run();
            restoreFont = null;
        }
        stage = null;
        surface.close();
        super.removed();
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override public boolean shouldCloseOnEsc() {
        return (editor == null || editor.capturing() < 0) && !(host.scene().tree().overlayManager().top()
                instanceof OreModSwitcherDrawer drawer && drawer.isOpen());
    }

    static String tr(String key, Object... args) {
        return Component.translatable(UI + key, args).getString();
    }
}

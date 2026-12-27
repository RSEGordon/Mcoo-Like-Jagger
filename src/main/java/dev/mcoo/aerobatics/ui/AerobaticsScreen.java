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
import dev.hiore.components.OreIcon;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreModSwitcherDrawer;
import dev.hiore.components.OreWidget;
import dev.hiore.components.TextAlign;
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
import java.util.Objects;
import java.util.function.Predicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;

/** One mounted HiOre host for the whole Vue settings panel, including the garage draft. */
public final class AerobaticsScreen extends Screen {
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
    private String carId;
    private BindingEditor editor;
    private HiOreHost host;
    private OreWidget layout;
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
        // HiOre renders HD glyphs at a minimum of 1 physical pixel per design
        // unit. Spend the outer margin first on small windows (e.g. 854 x 480).
        int scale = OreGuiScale.scale();
        int margin = Math.clamp(Math.min(OreGuiScale.width() * scale - WIDTH,
                OreGuiScale.height() * scale - HEIGHT) / (2 * scale), 0, 12);
        host = HiOreHost.mount(this, SceneBuilder.create(WIDTH, HEIGHT).theme(Panel.THEME)
                .fitPolicy(FitPolicy.CONTAIN).maxFitScale(16).fitMargin(margin)
                .padding(Space.NONE).gap(Space.NONE).build().withTransparentRoot());
        layout = null;
        rebuild();
        if (garage == null) BindingEditor.bindInput(this, () -> editor);
    }

    private ComponentContext newContext() {
        var source = new Fabric26TextSource();
        var theme = Panel.THEME;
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
        if (layout == null) host.scene().root().addChild(Panel.backdrop(context, WIDTH, HEIGHT));
        Panel brand = new Panel(context, 136, 60);
        Panel navigation = new Panel(context, 136, 204);
        Panel links = new Panel(context, 136, 76);
        Panel header = new Panel(context, 576, 44);
        Panel tabs = new Panel(context, 576, 28);
        Panel body = new Panel(context, 576, 298);
        Panel footer = new Panel(context, 576, 26);
        brand.put(new OreIcon(context, HiOreHub.LOGO, 38), 4, 9, 38, 38);
        brand.label("Mcoo Like Jagger", TypeRole.BODY, 49, 15, 87);
        brand.label("v" + VERSION, TypeRole.LABEL, 49, 32, 87);
        brand.rule(4, 59, 128);
        new NavItem(header, "close", "close", "", false, this::onClose, 548, 6, 28, 28);
        if (garage != null) {
            new GaragePage(this, garage).build(navigation, links, header, tabs, body, footer);
        } else {
            buildNavigation(navigation, links, header, tabs);
            footer.rule(0, 0, 576);
            saved = footer.label("", TypeRole.LABEL, 432, 6, 144, 1, TextAlign.END);
            refreshSaved();
            var hint = footer.note("", 0, 6, 421, 2);
            switch (section) {
                case CONTROL, AIDS -> {
                    if (page == Page.GROUND) {
                        refreshStatus = new GroundPage(this, settings).build(body, hint, section, carId);
                    } else {
                        refreshStatus = new FlightPage(this, settings).build(body, hint, page);
                    }
                }
                case BINDINGS -> editor.build(body, hint);
                case CAMERA -> new CameraPage(this, settings).build(body, hint, page);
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
        var root = host.scene().root();
        host.scene().tree().clearFocus();
        if (layout != null) root.removeChild(layout);
        layout = model.withTransparentRoot().instantiate(context).root();
        layout.style().width(WIDTH).height(HEIGHT).padding(new Insets(0, 0, 0, 0)).gap(0);
        root.addChild(layout);
        host.scene().layout(new Rect2f(0, 0, WIDTH, HEIGHT));
        refreshStatus.run();
    }

    private void buildNavigation(Panel navigation, Panel links, Panel header, Panel tabs) {
        navigation.label(tr("vehicles"), TypeRole.LABEL, 10, 5, 120);
        for (Page target : Page.values()) {
            new NavItem(navigation, target.key, target.key, tr(target.key + "_tab"), target == page, () -> {
                if (target == page || editor.capturing() >= 0) return;
                if (pendingSave > 0) changed();
                page = target;
                section = Section.CONTROL;
                rebuild();
            }, 0, 25 + target.ordinal() * 42, 136, 36);
        }
        links.rule(4, 0, 128);
        new NavItem(links, "switch", "switch", tr("switch"), false, () -> host.openModSwitcher(ID),
                0, 8, 136, 32);
        new NavItem(links, "hub", "hub", tr("hub"), false, () -> {
            var mc = Minecraft.getInstance();
            HiOreModHubScreen.open(mc.level == null ? new TitleScreen() : null);
        }, 0, 43, 136, 32);
        header.label(tr(page.key + "_title"), TypeRole.TITLE, 0, 1, 350);
        header.label(tr(page.key + "_intro"), TypeRole.LABEL, 0, 30, 362);
        boolean enabled = switch (page) {
            case FLIGHT -> settings.enabled;
            case GROUND -> settings.groundEnabled;
            case SHIP -> settings.spaceshipEnabled;
            case HELI -> settings.heliEnabled;
        };
        // The visible page owns its toggle even when another vehicle is being piloted.
        var mode = header.toggle(tr(page.key + "_mode"), 393, 10, 142, enabled, on -> {
            switch (page) {
                case FLIGHT -> settings.enabled = on;
                case GROUND -> settings.groundEnabled = on;
                case SHIP -> settings.spaceshipEnabled = on;
                case HELI -> settings.heliEnabled = on;
            }
            changed();
            if (page == Page.GROUND && section == Section.CONTROL) rebuild();
        }, TextAlign.END);
        mode.setEnabled(page != Page.GROUND || AerobaticsClient.groundAvailable());
        tabs.rule(0, 27, 576);
        int x = 0;
        for (Section target : Section.values()) {
            if (target == Section.AIDS && page != Page.GROUND) continue;
            String label = target == Section.CONTROL && page == Page.GROUND ? "quick" : target.key;
            var tab = new NavItem(tabs, target.key, null, tr(label), target == section, () -> {
                if (target == section || editor.capturing() >= 0) return;
                section = target;
                rebuild();
            }, x, 0, 0, 28);
            x += Math.round(tab.style().width()) + 13;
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
        if (garage != null && HiOreScreenRegistry.open("flymetothemcoo:garage")) return;
        Minecraft.getInstance().gui.setScreen(parent);
    }

    @Override public void removed() {
        if (pendingSave > 0) changed();
        if (editor != null) editor.cancel();
        if (restoreFont != null) {
            restoreFont.run();
            restoreFont = null;
        }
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

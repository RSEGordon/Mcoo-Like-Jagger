package dev.mcoo.aerobatics;

import com.mojang.blaze3d.platform.InputConstants;
import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.ProviderMetadata;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.FlightController;
import dev.mcoo.aerobatics.integration.FlightProvider;
import dev.mcoo.aerobatics.integration.GroundProvider;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.LoggerFactory;

public final class AerobaticsClient implements ClientModInitializer {
    public static final String MOD_ID = "mcoo_like_jagger";
    public static final int STRAFE_LEFT = 8, STRAFE_RIGHT = 9;
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve(MOD_ID + ".json");
    private static final boolean NATIVE_KEY_PRIORITY = hasNativeKeyPriority();
    private static Settings settings;
    private static KeyMapping[] keys;
    private static KeyMapping[] road;
    private static KeyMapping[] ship;
    private static KeyMapping[] heli;
    public static KeyMapping[] heliBindings() { return heli.clone(); }
    public static boolean helicopter() { return "HELICOPTER".equals(pilotedProfile()); }
    private static boolean groundAvailable;
    private static FlightProvider provider;
    private static String lastNotice = "";
    private static int cooldown;
    private static boolean saveFailed;

    @Override public void onInitializeClient() {
        settings = Settings.load(CONFIG);
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "controls"));
        String[] names = {"down", "up", "left", "right", "increase", "decrease", "toggle", "settings",
                "strafe_left", "strafe_right"};
        int[] codes = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D,
                GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_UNKNOWN, GLFW.GLFW_KEY_UNKNOWN,
                GLFW.GLFW_KEY_Z, GLFW.GLFW_KEY_C};
        keys = new KeyMapping[names.length];
        for (int i = 0; i < keys.length; i++) {
            keys[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + MOD_ID + "." + names[i], codes[i], category));
        }
        String[] shipNames = {"thrust","brake","bank_left","bank_right","rise","sink","boost","translate_mode"};
        int[] shipCodes = {GLFW.GLFW_KEY_W,GLFW.GLFW_KEY_S,GLFW.GLFW_KEY_A,GLFW.GLFW_KEY_D,GLFW.GLFW_KEY_SPACE,
                GLFW.GLFW_KEY_LEFT_CONTROL,GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_KEY_Z};
        ship = new KeyMapping[shipNames.length];
        for (int i=0;i<ship.length;i++) ship[i] = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key." + MOD_ID + ".star_" + shipNames[i],shipCodes[i],category));
        String[] heliNames={"raise","lower","left","right","hover","fine","level"};
        int[] heliCodes={GLFW.GLFW_KEY_W,GLFW.GLFW_KEY_S,GLFW.GLFW_KEY_A,GLFW.GLFW_KEY_D,
                GLFW.GLFW_KEY_SPACE,GLFW.GLFW_KEY_LEFT_SHIFT,GLFW.GLFW_KEY_X};
        heli=new KeyMapping[heliNames.length];
        for(int i=0;i<heli.length;i++) heli[i]=KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key."+MOD_ID+".heli_"+heliNames[i],heliCodes[i],category));
        provider = new FlightProvider(settings, keys);
        net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath(MOD_ID,"ship_cursor"), (gui,tick) -> provider.drawShipHud(gui));
        String version = FabricLoader.getInstance().getModContainer(MOD_ID).orElseThrow().getMetadata().getVersion().getFriendlyString();
        FlyMeApi.registerFlightSimProvider(provider, ProviderMetadata.of(MOD_ID, "Mcoo Like Jagger", version));
        String[] actions = {"drive", "reverse", "steer_left", "steer_right", "handbrake", "shift_up", "shift_down"};
        int[] defaults = {GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_SPACE,
                GLFW.GLFW_KEY_RIGHT_BRACKET, GLFW.GLFW_KEY_LEFT_BRACKET};
        road = new KeyMapping[actions.length];
        for (int i = 0; i < road.length; i++) {
            road[i] = KeyMappingHelper.registerKeyMapping(new KeyMapping("key." + MOD_ID + ".road_" + actions[i], defaults[i], category));
        }
        try {
            Class.forName("dev.flymetothemcoo.api.GroundInputSink").getMethod("requestDrift");
            Class.forName("dev.flymetothemcoo.api.CameraOverrideHandle").getMethod("setGroundLook", float.class, float.class);
            groundAvailable = GroundProvider.register(road, settings, version);
        } catch (ClassNotFoundException | NoSuchMethodException ignored) { /* Older flight-only host. */ }
        if (groundAvailable) {
            try {
                Class.forName("dev.flymetothemcoo.api.GroundTuningAddon");
                serverEditor=dev.mcoo.aerobatics.ui.GarageEditor.register();
            } catch (ClassNotFoundException ignored) {
                try {
                    Class.forName("dev.flymetothemcoo.api.GarageTuning");
                    dev.mcoo.aerobatics.ui.AerobaticsScreen.registerPreviewEditor();
                } catch (ClassNotFoundException legacy) { /* Older garage. */ }
            }
            var hud=new dev.mcoo.aerobatics.ui.RacingHud();
            ClientTickEvents.END_CLIENT_TICK.register(hud::tick);
            net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry.addLast(
                    Identifier.fromNamespaceAndPath(MOD_ID,"racing"),(gui,tick)->hud.draw(gui));
            ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->hud.clear());
            net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(client->hud.clear());
        }
        AerobaticsScreen.register();
        ClientTickEvents.START_CLIENT_TICK.register(AerobaticsClient::tick);
        ScreenEvents.BEFORE_INIT.register((client, screen, w, h) -> provider.suspendInput());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            provider.onControlLost();
            lastNotice = "";
            cooldown = 0;
        });
    }

    public static Settings settings() { return settings; }
    private static boolean serverEditor;
    public static boolean serverEditor() { return serverEditor; }
    public static KeyMapping[] groundBindings() { return road.clone(); }
    public static KeyMapping[] shipBindings() { return ship.clone(); }
    public static boolean groundAvailable() { return groundAvailable; }
    public static boolean driving() { return groundAvailable && GroundProvider.driving(); }
    public static boolean enabled() {
        return settings.enabledFor(pilotedProfile());
    }

    public static void setEnabled(boolean enabled) {
        settings.setEnabledFor(pilotedProfile(), enabled);
    }

    private static String pilotedProfile() {
        return FlyMeApi.currentVehicleAttitude().filter(VehicleAttitude::localPlayerPiloting)
                .map(VehicleAttitude::flightProfile).orElse(null);
    }

    public static KeyMapping[] bindings() { return keys.clone(); }
    public static boolean capture(double dx) { return capture(dx, 0); }
    public static boolean capture(double dx, double dy) { return provider != null && provider.capture(dx, dy); }
    public static boolean flying() { return provider != null && provider.flying(); }
    public static boolean freezesCameraInPausedGame(Minecraft client) {
        return provider != null && provider.freezesCameraInPausedGame(client)
                || groundAvailable && GroundProvider.pausedCamera(client);
    }
    public static boolean spaceshipPiloting() {
        return provider != null && provider.spaceshipPiloting();
    }

    private static boolean hasNativeKeyPriority() {
        try {
            dev.flymetothemcoo.api.FlightSimControlProvider.class.getMethod("priorityKeyMappings");
            return true;
        } catch (NoSuchMethodException ignored) {
            return false;
        }
    }

    public static List<KeyMapping> priorityKeys(InputConstants.Key key) {
        return provider == null || NATIVE_KEY_PRIORITY ? List.of() : provider.priorityKeys(key);
    }
    public static boolean fixedPitchCamera() { return provider != null && provider.fixedPitchCamera(); }
    public static VehicleAttitude cameraAttitude() {
        return provider == null ? null : provider.cameraAttitude();
    }
    public static void saveTune(String id, Settings draft) throws IOException {
        settings.saveTune(id,draft,CONFIG);
    }

    public static void save() {
        try {
            settings.save(CONFIG);
            saveFailed = false;
        } catch (IOException ex) {
            LoggerFactory.getLogger(MOD_ID).error("Cannot save flight settings", ex);
            saveFailed = true;
        }
    }
    public static void changed() {
        save();
        provider.releaseIfInvalid();
        lastNotice = "";
        cooldown = 0;
    }

    private static void tick(Minecraft mc) {
        provider.releaseIfInvalid();
        boolean accepts = mc.player != null && mc.gui.screen() == null && mc.isWindowActive() && mc.gui.overlay() == null;
        while (keys[6].consumeClick()) {
            if (accepts) {
                setEnabled(!enabled());
                changed();
                announce(mc, status());
            }
        }
        while (keys[7].consumeClick()) {
            if (accepts) {
                AerobaticsScreen.open();
                accepts = false;
            }
        }
        while (ship[7].consumeClick()) {
            if (accepts && spaceshipPiloting() && flying()) provider.togglePrecision();
        }
        if (!accepts || !mc.player.isPassenger() || !enabled()) {
            lastNotice = "";
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        boolean controlling = provider.owns(caps);
        if (controlling && (!settings.assist || "MANUAL".equals(provider.assistance()))) {
            lastNotice = "";
            return;
        }
        String message = controlling ? tr("active") + " · " + assistStatus() : status();
        if (!message.equals(lastNotice)) announce(mc, message);
    }

    private static void announce(Minecraft mc, String message) {
        mc.player.sendOverlayMessage(Component.literal(message));
        lastNotice = message;
        cooldown = 22;
    }

    private static String tr(String id) {
        return Component.translatable(MOD_ID + ".state." + id).getString();
    }

    public static String status() {
        if (saveFailed) return tr("save_failed");
        if (!enabled()) return tr("off");
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.isPassenger()) return tr("board");
        var attitude = FlyMeApi.currentVehicleAttitude().orElse(null);
        FlightControlCapabilities caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (attitude != null && !attitude.localPlayerPiloting()) return tr("passenger");
        String profile = caps != null ? caps.flightProfile() : attitude == null ? "" : attitude.flightProfile();
        if (!profile.isBlank() && !known(profile)) return tr("unsupported");
        if (caps == null) return tr("waiting");
        if (!caps.independentAxes()) return tr("channel");
        if (!FlightController.supports(caps)) return tr("unsupported");
        if (mc.gui.screen() != null || !mc.isWindowActive() || mc.isPaused()) return tr("paused");
        return tr(provider.owns(caps) ? "active" : "ready");
    }

    private static boolean known(String profile) {
        return "AIRPLANE".equals(profile) || "HELICOPTER".equals(profile)
                || "ROTORCRAFT".equals(profile) || Settings.SPACESHIP.equals(profile);
    }

    public static String assistStatus() {
        if (!enabled()) return tr("inactive");
        if (!settings.assist) return tr("MANUAL");
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (provider.owns(caps)) return tr(provider.assistance());
        if (caps == null) return tr("auto");
        if (!FlightController.supports(caps)) return tr("unavailable");
        return tr("AIRPLANE".equals(caps.flightProfile()) ? "LEVEL" : "rotor");
    }
}

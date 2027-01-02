package lab;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

public final class Probe implements ClientModInitializer {
    public static boolean focus = true;
    private static final String PROFILE = System.getProperty("lab.profile","helicopter");
    public static boolean withholdPose;
    private int ticks, ready;
    private boolean started, entered, finished;

    public interface MouseFeed { void lab$move(double dx, double dy); }

    public static void mouse(double dx, double dy) {
        ((MouseFeed)(Object)Minecraft.getInstance().mouseHandler).lab$move(dx,dy);
    }
    public static void shot(Minecraft mc) {
        Screenshot.grab(mc, false);
    }

    @Override public void onInitializeClient() {
        if (!Files.isRegularFile(Path.of(".aero-test-only"))) throw new IllegalStateException("Wrong game directory");
        if (PROFILE.equals("inverted_ship") || PROFILE.equals("inverted_plane"))
            InvertedCheck.register(PROFILE.equals("inverted_ship"));
        if (PROFILE.equals("lifecycle")) {
            System.out.println("[LAB] existing providers=" + dev.flymetothemcoo.api.FlyMeApi.registeredFlightSimProviderCount());
            dev.flymetothemcoo.api.FlyMeApi.registerFlightSimProvider(new Lifecycle());
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }
    private void tick(Minecraft mc) {
        if (finished) return;
        try {
            if (++ticks % 160 == 0) System.out.println("[LAB] heartbeat " + ticks + " screen=" + mc.gui.screen());
            if (ticks > 2400) throw new IllegalStateException("timeout");
            if (mc.gui.screen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                throw new IllegalStateException("disconnected during " + PROFILE);
            }
            if (PROFILE.equals("hub") && !started && HubCheck.beforeWorld(mc)) return;
            if (!started && mc.gui.screen() instanceof TitleScreen && mc.gui.overlay()==null) {
                started = true;
                int distance = Integer.getInteger("lab.distance", 0);
                if (distance > 0) {
                    mc.options.graphicsPreset().set(net.minecraft.client.GraphicsPreset.CUSTOM);
                    mc.options.renderDistance().set(distance);
                    mc.options.simulationDistance().set(Integer.getInteger("lab.simulation", 5));
                }
                if (PROFILE.equals("legacy_guest") || PROFILE.equals("baseline_guest")) {
                    LegacyCheck.connect(mc);
                    return;
                }
                String world = "Flight-" + PROFILE + "-" + System.currentTimeMillis();
                mc.createWorldOpenFlows().createFreshLevel(world,
                    new LevelSettings(world, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                        true, WorldDataConfiguration.DEFAULT), new WorldOptions(26849L,false,false),
                    regs -> regs.lookupOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT)
                        .value().createWorldDimensions(), mc.gui.screen());
                return;
            }
            if (!entered && mc.player != null && mc.level != null && mc.gui.screen()==null && mc.gui.overlay()==null) {
                entered = true;
                System.out.println("[LAB] world loaded, virtual focus=" + mc.isWindowActive());
                int view = mc.options.renderDistance().get(), simulation = mc.options.simulationDistance().get();
                System.out.println("[LAB] actual view=" + view + " simulation=" + simulation);
                int requested = Integer.getInteger("lab.distance", 0);
                if (requested > 0 && (view != requested || simulation != Integer.getInteger("lab.simulation", 5)))
                    throw new AssertionError("graphics preset overrode the lab distances");
                mc.mouseHandler.grabMouse();
            }
            if (!entered || mc.player==null) return;
            // Let local chunk loading settle before sending flight inputs.
            int warmup = PROFILE.startsWith("legacy_") || PROFILE.startsWith("baseline_") ? 20 : 120;
            if (++ready < warmup) return;
            int t = ready - warmup;
            if (Boolean.getBoolean("lab.timing")) TelemetryTrace.sample(mc, t);
            if (PROFILE.equals("hub")) {
                if (HubCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("reticle")) {
                if (ShipCheck.reticle(mc,t)) stop(mc);
            } else if (PROFILE.equals("legacy_host") || PROFILE.equals("baseline_host")) {
                if (LegacyCheck.host(mc,t)) stop(mc);
            } else if (PROFILE.equals("legacy_guest") || PROFILE.equals("baseline_guest")) {
                if (LegacyCheck.guest(mc,t)) stop(mc);
            } else if (PROFILE.equals("baseline")) {
                if (t == 0) mc.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:helicopter");
                if (t == 30) {
                    System.out.println("[LAB] no add-on, native pilot=" + mc.player.isPassenger());
                    shot(mc);
                }
                if (t > 45) stop(mc);
            } else if (PROFILE.startsWith("gravel") || PROFILE.startsWith("sand")) {
                if (DriftCheck.surface(mc,t,PROFILE)) stop(mc);
            } else if (PROFILE.startsWith("spin_") || PROFILE.startsWith("brake_turn")) {
                if (GripReplay.step(mc,t,PROFILE)) stop(mc);
            } else if (PROFILE.equals("spin")) {
                if (DriftCheck.spin(mc,t)) stop(mc);
            } else if (PROFILE.equals("power_drift") || PROFILE.equals("handbrake_drift")) {
                if (DriftCheck.driftEntry(mc,t,PROFILE.equals("handbrake_drift"))) stop(mc);
            } else if (PROFILE.startsWith("grip_")) {
                if (GripReplay.step(mc,t,PROFILE.substring(5))) stop(mc);
            } else if (PROFILE.startsWith("turn_")) {
                if (DriftCheck.brakeTurn(mc,t,PROFILE)) stop(mc);
            } else if (PROFILE.equals("countersteer")) {
                if (DriftCheck.countersteer(mc,t)) stop(mc);
            } else if (PROFILE.equals("wheel_assists")) {
                if (DriftCheck.assists(mc,t)) stop(mc);
            } else if (PROFILE.equals("pedals")) {
                if (DriftCheck.pedals(mc,t)) stop(mc);
            } else if (PROFILE.equals("workshop") || PROFILE.equals("workshop_awd")) {
                if (GarageCheck.workshop(mc,t,PROFILE.equals("workshop_awd"))) stop(mc);
            } else if (PROFILE.equals("official_tune")) {
                if(GarageCheck.official(mc,t)) stop(mc);
            } else if (PROFILE.startsWith("garage_")) {
                if(GarageCheck.run(mc,t,PROFILE.equals("garage_plain"))) stop(mc);
            } else if (PROFILE.equals("drivetrain")) {
                if (DriftCheck.drivePacks(mc,t)) stop(mc);
            } else if (PROFILE.equals("race_hud")) {
                if (DriftCheck.hud(mc,t)) stop(mc);
            } else if (PROFILE.equals("road_tune")) {
                if (DriftCheck.tuning(mc,t)) stop(mc);
            } else if (PROFILE.equals("road_camera")) {
                if (DriftCheck.camera(mc,t)) stop(mc);
            } else if (PROFILE.equals("counter")) {
                if (DriftCheck.counter(mc,t)) stop(mc);
            } else if (PROFILE.startsWith("mustang")) {
                if (DriftCheck.mustang(mc,t)) stop(mc);
            } else if (PROFILE.equals("weather")) {
                if (DriftCheck.weather(mc,t)) stop(mc);
            } else if (PROFILE.equals("drift")) {
                if (DriftCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("plane_pad")) {
                if ((Boolean)Class.forName("lab.pad.PadCheck").getMethod("plane", Minecraft.class, int.class)
                        .invoke(null, mc, t)) stop(mc);
            } else if (PROFILE.equals("road_pad")) {
                if ((Boolean)Class.forName("lab.pad.PadCheck").getMethod("road", Minecraft.class, int.class)
                        .invoke(null, mc, t)) stop(mc);
            } else if (PROFILE.equals("pad")) {
                if ((Boolean)Class.forName("lab.pad.PadCheck").getMethod("step", Minecraft.class, int.class)
                        .invoke(null, mc, t)) stop(mc);
            } else if (PROFILE.equals("ship_ui")) {
                if (t==0) {
                    mc.getWindow().setWidth(3840);
                    mc.getWindow().setHeight(2160);
                    mc.gameRenderer.resize(3840,2160);
                    mc.resizeGui();
                }
                if (t==3) AerobaticsScreen.open();
                if (t==10) HubCheck.nav(mc.gui.screen(),"ship");
                if (t==25 || t==45 || t==64) HubCheck.shot(mc,"ship"+t);
                if (t==31 || t==49) {
                    var toggles = HubCheck.widgets(mc.gui.screen(),dev.hiore.components.OreToggle.class);
                    if (toggles.size()!=4) throw new AssertionError("missing ship switches");
                    for (var button : toggles.subList(1,4)) GarageCheck.click(button,.5f);
                    HubCheck.nav(mc.gui.screen(),t==31 ? "camera" : "input");
                }
                if(t==60) {
                    var cfg=dev.mcoo.aerobatics.config.Settings.load(Path.of("config/mcoo_like_jagger.json"));
                    if (cfg.shipBank || cfg.shipMotion || cfg.shipFov || cfg.shipTether || cfg.shipLevel || cfg.shipHud || !cfg.spaceshipEnabled)
                        throw new AssertionError("ship switches");
                    if (HubCheck.widgets(mc.gui.screen(),dev.hiore.components.OreKeybind.class).size()!=9)
                        throw new AssertionError("ship key count");
                    System.out.println("[LAB] ship switches persisted");
                }
                if(t>72) stop(mc);
            } else if (PROFILE.equals("ship_coast") || PROFILE.equals("ship_fallback") || PROFILE.startsWith("ship_gap")) {
                if (ShipCheck.coast(mc, t, PROFILE)) stop(mc);
            } else if (PROFILE.equals("inverted_ship") || PROFILE.equals("inverted_plane")) {
                if (InvertedCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("starship")) {
                if (ShipCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("droplet_pad")) {
                if ((Boolean)Class.forName("lab.pad.PadCheck").getMethod("spaceshipStep", Minecraft.class, int.class)
                        .invoke(null, mc, t)) stop(mc);
            } else if (PROFILE.equals("lifecycle")) {
                if (Lifecycle.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("camera_offsets")) {
                if (CameraOffsetCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("camera_roll")) {
                if (CameraOffsetCheck.rollStep(mc,t)) stop(mc);
            } else if (PROFILE.equals("jet") || PROFILE.equals("legacy_jet") || PROFILE.equals("reheat")) {
                if (NozzleCheck.step(mc,t,PROFILE.equals("reheat"))) stop(mc);
            } else if (PROFILE.equals("wheels")) {
                if (WheelCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("seat") || PROFILE.equals("burnout")) {
                if (SeatCheck.step(mc,t,PROFILE.equals("burnout"))) stop(mc);
            } else if (PROFILE.equals("body_loop")) {
                if (BodyFlightCheck.airplane(mc,t)) stop(mc);
            } else if (PROFILE.equals("rotor_look")) {
                if (BodyFlightCheck.rotor(mc,t)) stop(mc);
            } else if (PROFILE.equals("droplet")) {
                if (BodyFlightCheck.droplet(mc,t)) stop(mc);
            } else if (PROFILE.equals("droplet_speed")) {
                if (BodyFlightCheck.dropletSpeed(mc,t)) stop(mc);
            } else if (PROFILE.equals("heli_pad")) {
                if ((Boolean)Class.forName("lab.pad.PadCheck").getMethod("heliStep", Minecraft.class, int.class)
                        .invoke(null, mc, t)) stop(mc);
            } else if (PROFILE.equals("heli_collective") || PROFILE.equals("heli_feel") || PROFILE.equals("heli_roll") || PROFILE.equals("heli_rescue")) {
                if (HeliCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("helicopter_axes")) {
                if (BodyFlightCheck.helicopterAxes(mc,t)) stop(mc);
            } else if (PROFILE.equals("bank_look")) {
                if (BodyFlightCheck.bankLook(mc,t)) stop(mc);
            } else if (PROFILE.equals("plane_feel") || PROFILE.equals("plane_cruise")) {
                if (BodyFlightCheck.planeFeel(mc, t, PROFILE.equals("plane_cruise"))) stop(mc);
            } else if (PROFILE.equals("cockpit_snap")) {
                if (BodyFlightCheck.cockpitSnap(mc,t)) stop(mc);
            } else if (PROFILE.equals("key_priority")) {
                if (KeyPriorityCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("fa_pitch")) {
                if (FaPitchCheck.step(mc,t)) stop(mc);
            } else if (PROFILE.equals("ui")) {
                if (ui(mc,t)) stop(mc);
            } else if (FlightScenario.step(mc,t)) stop(mc);
        } catch (Throwable x) {
            TelemetryTrace.report();
            System.out.println("[LAB] FAILED " + x);
            x.printStackTrace();
            finished = true;
            mc.stop();
        }
    }
    private void stop(Minecraft mc) {
        finished = true;
        TelemetryTrace.report();
        System.out.println("[LAB] complete " + PROFILE);
        mc.stop();
    }
    private boolean ui(Minecraft mc, int t) throws Exception {
        if (t==0) {
            System.out.println("[LAB] HiOre entries=" + HiOreScreenRegistry.entries());
            System.out.println("[LAB] loaded preferences enabled=" + AerobaticsClient.settings().enabled);
            System.out.println("[LAB] garage request=" + HiOreScreenRegistry.open("flymetothemcoo:garage"));
        }
        if (t==35) {
            System.out.println("[LAB] garage=" + mc.gui.screen());
            shot(mc);
        }
        if (t==45) System.out.println("[LAB] settings open=" + HiOreScreenRegistry.open("mcoo_like_jagger:settings"));
        if (t==65 || t==106) {
            if (!(mc.gui.screen() instanceof AerobaticsScreen)) throw new AssertionError("settings screen");
            System.out.println("[LAB] settings " + t + " " + AerobaticsClient.status());
            shot(mc);
        }
        if (t==66) HubCheck.nav(mc.gui.screen(),"input");
        if (t==70) {
            var screen = mc.gui.screen();
            var all = HubCheck.widgets(screen,dev.hiore.components.OreKeybind.class)
                    .toArray(dev.hiore.components.OreKeybind[]::new);
            if (all.length != 10 || java.util.Arrays.stream(all).anyMatch(k -> k.isConflict())) {
                throw new AssertionError("default fields");
            }
            var field = all[6];
            var key = AerobaticsClient.bindings()[6];
            Runnable listen = () -> {
                float x = field.bounds().x()+4, y = field.bounds().y()+4;
                field.pointerDown(x, y);
                field.pointerUp(x, y);
                if (!field.isCapturing()) throw new AssertionError("not capturing");
            };
            java.util.function.IntConsumer press = k ->
                    net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents.allowKeyPress(screen)
                            .invoker().allowKeyPress(screen,new net.minecraft.client.input.KeyEvent(k,0,0));
            listen.run();
            press.accept(87);
            if (!field.isConflict() || !all[0].isConflict()) throw new AssertionError("W conflict");
            listen.run();
            press.accept(256);
            if (field.isCapturing() || !key.same(AerobaticsClient.bindings()[0])) throw new AssertionError("escape");
            listen.run();
            net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseClick(screen).invoker()
                    .allowMouseClick(screen,new net.minecraft.client.input.MouseButtonEvent(0,0,
                            new net.minecraft.client.input.MouseButtonInfo(4,0)));
            if (field.isCapturing() || !key.matches(InputConstants.Type.MOUSE.getOrCreate(4))) throw new AssertionError("mouse");
            listen.run();
            press.accept(261);
            if (!key.isUnbound() || field.isConflict()) throw new AssertionError("delete");
            System.out.println("[LAB] PASS ten OreKeybind fields, conflict mark, Esc, mouse button and Delete");
            checkSliders((AerobaticsScreen) screen);
        }
        if (t==75) mc.gui.setScreen(null);
        if (t==81) {
            var saved = dev.mcoo.aerobatics.config.Settings.load(
                    Path.of("config/mcoo_like_jagger.json"));
            boolean supported = dev.mcoo.aerobatics.integration.FlightProvider.supportsCameraOffset();
            if (saved.cameraRight != (supported ? 4 : 0)
                    || saved.cameraUp != (supported ? 4 : 0)
                    || saved.cameraDistance != (supported ? 8 : 0) || saved.stickCurve != .5) {
                throw new AssertionError("camera offsets or stick curve were not saved");
            }
            System.out.println("[LAB] PASS stick curve saved at " + saved.stickCurve);
            System.out.println("[LAB] PASS camera offset persistence supported=" + supported);
            var key = AerobaticsClient.bindings()[7];
            key.setKey(InputConstants.Type.KEYSYM.getOrCreate(295));
            KeyMapping.resetMapping();
            KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(295));
        }
        if (t==111) mc.gui.setScreen(null);
        return t>=120;
    }

    private static void checkSliders(AerobaticsScreen screen) throws Exception {
        HubCheck.nav(screen,"control");
        var sliders = HubCheck.widgets(screen,dev.hiore.components.OreSlider.class);
        if (sliders.size()!=5) throw new AssertionError("five flight sliders");
        GarageCheck.click(sliders.get(4),.75f);
        HubCheck.nav(screen,"camera");
        sliders = HubCheck.widgets(screen,dev.hiore.components.OreSlider.class);
        if (sliders.size()!=3) throw new AssertionError("three camera sliders");
        boolean supported = dev.mcoo.aerobatics.integration.FlightProvider.supportsCameraOffset();
        for (var slider : sliders) {
            if (slider.isEnabled()!=supported) throw new AssertionError("camera slider availability");
            if (supported) GarageCheck.click(slider,.75f);
        }
        System.out.println("[LAB] PASS three camera sliders supported=" + supported);
    }
}

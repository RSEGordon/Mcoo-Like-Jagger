package dev.mcoo.aerobatics.integration;

import com.mojang.blaze3d.platform.InputConstants;
import dev.flymetothemcoo.api.AdvancedVehicleInputSink;
import dev.flymetothemcoo.api.CameraFollowOptions;
import dev.flymetothemcoo.api.CameraOverrideHandle;
import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.IndependentFlightSimControlProvider;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.flymetothemcoo.api.VehicleInputSink;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.FlightController;
import dev.mcoo.aerobatics.control.ShipPilot;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.input.VehicleBindings;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import static dev.mcoo.aerobatics.integration.FlyMeCapabilities.*;

public final class FlightProvider implements IndependentFlightSimControlProvider {
    private final AircraftControls aircraft;
    private final HelicopterControls helicopter;
    private final SpaceshipControls spaceship;
    private final List<String> flightPriority, strafePriority, shipPriority, heliPriority;
    private HudState hud;

    public void togglePrecision() { spaceship.togglePrecision(); }

    private final Settings settings;
    private final VehicleBindings.Flight keys;
    private CameraOverrideHandle camera;
    private String owner;
    private static final int MAX_COAST_GAP_TICKS = 5;
    private static final long MAX_COAST_GAP_NANOS = 300_000_000L;
    private record PendingCruise(String instance, int vehicle, int tick, long nanos, float target) {}
    private PendingCruise pendingCruise;
    private String assistance;
    private double dx;
    private double dy;
    private float lookYaw, lookPitch;
    private boolean interrupted;
    record PadView(boolean rear, float yaw, float pitch) {}
    static java.util.function.Supplier<PadView> padViewSource = () -> null;
    private PadView padView, previousPadView;

    public FlightProvider(Settings settings, VehicleBindings controls) {
        this.settings = settings;
        keys = controls.flight;
        aircraft = new AircraftControls(settings, keys);
        spaceship = new SpaceshipControls(settings, controls.ship);
        helicopter = new HelicopterControls(settings, controls.heli);
        flightPriority = names(keys.basic);
        strafePriority = names(keys.all);
        shipPriority = withShortcuts(controls.ship.all);
        heliPriority = withShortcuts(controls.heli.all);
    }

    private static List<String> names(List<KeyMapping> bindings) {
        return bindings.stream().map(KeyMapping::getName).toList();
    }

    private List<String> withShortcuts(List<KeyMapping> bindings) {
        var all = new ArrayList<>(bindings);
        all.add(keys.toggle);
        all.add(keys.settings);
        return names(all);
    }

    public static boolean supportsCameraOffset() {
        return CAMERA_OFFSET != null;
    }

    private void applyCameraOffset() {
        try {
            // A declined optional position adjustment does not affect flight arbitration.
            if (CAMERA_OFFSET != null) {
                CAMERA_OFFSET.invokeExact(camera, (float) settings.cameraRight,
                        (float) settings.cameraUp, (float) settings.cameraDistance);
            }
            if (VIEW_PITCH != null) VIEW_PITCH.invokeExact(camera, 0f);
            if (VIEW_PITCH_LOCK != null) VIEW_PITCH_LOCK.invokeExact(camera, true);
        } catch (RuntimeException | Error ex) {
            throw ex;
        } catch (Throwable ex) {
            throw new IllegalStateException("Cannot submit the camera offset", ex);
        }
    }

    private static boolean acceptsInput() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.player != null && mc.player.isPassenger() && mc.level != null
                && mc.gui.screen() == null && mc.gui.overlay() == null && mc.isWindowActive()
                && mc.mouseHandler.isMouseGrabbed() && !mc.isPaused();
    }

    private boolean keepsCameraInMenu(FlightControlCapabilities caps) {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && mc.isWindowActive() && owns(caps)
                && (mc.gui.screen() != null || mc.gui.overlay() != null || mc.isPaused());
    }

    public boolean freezesCameraInPausedGame(Minecraft client) {
        return camera != null && client.isPaused()
                && keepsCameraInMenu(FlyMeApi.currentControlCapabilities().orElse(null));
    }

    public static boolean freeLook() {
        // Look up the actual remappable vanilla mapping, including a mouse button binding.
        KeyMapping look = KeyMapping.get("key.flymetothemcoo.free_look");
        return look != null && look.isDown();
    }

    public boolean owns(FlightControlCapabilities caps) {
        return camera != null && FlightController.supports(caps) && settings.enabledFor(caps.flightProfile())
                && caps.instanceId().equals(owner);
    }

    public String assistance() { return assistance; }

    public boolean flying() {
        return camera != null && acceptsInput() && owns(FlyMeApi.currentControlCapabilities().orElse(null));
    }

    public boolean spaceshipPiloting() {
        return SPACESHIP_AXES != null && acceptsInput() && FlyMeApi.currentControlCapabilities()
                .filter(caps -> caps.independentAxes() && Settings.SPACESHIP.equals(caps.flightProfile()))
                .isPresent();
    }

    // Called by newer Fly builds while the native spaceship controller owns the vehicle.
    public float[] spaceshipTravelInput() {
        PadInput pad = PadInput.current();
        return pad == null ? null : new float[] {pad.vertical(), pad.yaw(settings.stickCurve),
                pad.longitudinal(settings.stickCurve)};
    }

    public List<String> priorityKeyMappings() {
        if (camera == null || !acceptsInput()) return List.of();
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!owns(caps)) return List.of();
        if (Settings.SPACESHIP.equals(caps.flightProfile())) return shipPriority;
        if ("HELICOPTER".equals(caps.flightProfile())) return heliPriority;
        return hasStrafe(caps) ? strafePriority : flightPriority;
    }

    private static boolean hasStrafe(FlightControlCapabilities caps) {
        return Settings.SPACESHIP.equals(caps.flightProfile())
                || ROTOR_AXES != null && FlightController.rotorAxes(caps);
    }

    public List<KeyMapping> priorityKeys(InputConstants.Key key) {
        if (key.equals(InputConstants.UNKNOWN) || camera == null || !acceptsInput()) return List.of();
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!owns(caps)) return List.of();
        var flight = new ArrayList<KeyMapping>(2);
        // Keep safety and camera shortcuts usable even after players rebind them.
        var dismount = KeyMapping.get("key.flymetothemcoo.dismount");
        var look = KeyMapping.get("key.flymetothemcoo.free_look");
        if (dismount != null && dismount.matches(key)) flight.add(dismount);
        if (look != null && look.matches(key)) flight.add(look);
        for (var binding : hasStrafe(caps) ? keys.all : keys.basic) {
            if (binding.matches(key)) flight.add(binding);
        }
        return flight;
    }

    public boolean fixedPitchCamera() {
        if (VIEW_PITCH_LOCK == null || camera == null || !acceptsInput()) return false;
        return owns(FlyMeApi.currentControlCapabilities().orElse(null));
    }

    public float aircraftLook(boolean vertical, float original, float partialTick) {
        if (camera == null || (padView == null && !freeLook()) || !acceptsInput()) return original;
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!owns(caps)) return original;
        if (padView != null) {
            boolean front = Minecraft.getInstance().options.getCameraType().isMirrored();
            if (padView.rear()) return vertical || front ? 0f : 180f;
            // Match ground camera interpolation, but never sweep through 180° on RB.
            float angle = vertical ? padView.pitch() : padView.yaw();
            if (previousPadView != null && !previousPadView.rear()) {
                float from = vertical ? previousPadView.pitch() : previousPadView.yaw();
                angle = from + (angle - from) * Math.clamp(partialTick, 0f, 1f);
            }
            return vertical && !front ? -angle : angle;
        }
        if (!"AIRPLANE".equals(caps.flightProfile())) return original;
        if (!vertical) return lookYaw;
        // FlyMe rotates the camera's -Z forward axis about local X. F5 front has
        // already reversed the body frame, so its pitch offset must reverse too.
        return Minecraft.getInstance().options.getCameraType().isMirrored() ? lookPitch : -lookPitch;
    }

    public VehicleAttitude cameraAttitude() {
        if (camera == null || owner == null) return null;
        var pose = FlyMeApi.currentVehicleAttitude().orElse(null);
        return pose != null && pose.localPlayerPiloting() && owner.equals(pose.instanceId())
                && settings.enabledFor(pose.flightProfile())
                && Float.isFinite(pose.yaw()) ? pose : null;
    }

    public boolean capture(double horizontal, double vertical) {
        if (camera == null) return false;
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!acceptsInput() || !owns(caps)) {
            dx = dy = 0;
            interrupted = true;
            return false;
        }
        if (freeLook()) {
            dx = dy = 0;
            interrupted = true;
            if ("AIRPLANE".equals(caps.flightProfile())) {
                if (Double.isFinite(horizontal)) {
                    lookYaw = (float)Math.IEEEremainder(lookYaw + horizontal * settings.sensitivity, 360);
                }
                if (Double.isFinite(vertical)) {
                    double sign = Minecraft.getInstance().options.invertMouseY().get() ? -1 : 1;
                    lookPitch = (float)Math.clamp(lookPitch + vertical * sign * settings.sensitivity, -90, 90);
                }
                return true;
            }
            if (!hasStrafe(caps)) return false;
            if (Double.isFinite(horizontal)) lookYaw = (float)Math.clamp(lookYaw + horizontal*settings.shipSensitivity,-160,160);
            if (Double.isFinite(vertical)) lookPitch = (float)Math.clamp(lookPitch - vertical*settings.shipSensitivity,-75,75);
            return true;
        }
        if (!interrupted) {
            if (Double.isFinite(horizontal)) dx += horizontal;
            if (Double.isFinite(vertical)) dy += vertical;
        }
        return true;
    }

    @Override public boolean isActive(FlightSimContext ctx) {
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        return (acceptsInput() || keepsCameraInMenu(caps))
                && FlightController.supports(caps) && caps.instanceId().equals(ctx.instanceId())
                && settings.enabledFor(caps.flightProfile())
                && (!"HELICOPTER".equals(caps.flightProfile()) || FlightController.rotorAxes(caps) && FlyMeApi.collectiveAvailable())
                && (!Settings.SPACESHIP.equals(caps.flightProfile()) || SPACESHIP_AXES != null)
                && Float.isFinite(ctx.yaw()) && Float.isFinite(ctx.pitch()) && Float.isFinite(ctx.roll());
    }

    @Override public boolean sample(FlightSimContext ctx, VehicleInputSink sink) {
        if (!(sink instanceof AdvancedVehicleInputSink axes) || !isActive(ctx)) return false;
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!FlightController.supports(caps) || !caps.instanceId().equals(ctx.instanceId())) return false;
        if (owner != null && !owner.equals(ctx.instanceId())) onControlLost();
        var request = FlyMeApi.requestCameraOverride(AerobaticsClient.MOD_ID, ctx.instanceId(), CameraFollowOptions.FULL);
        if (request.isEmpty()) {
            onControlLost();
            return false;
        }
        camera = request.get();
        boolean submitted = false;
        try {
            boolean isShip = Settings.SPACESHIP.equals(caps.flightProfile());
            applyCameraOffset();
            boolean rotor = ROTOR_AXES != null && FlightController.rotorAxes(caps);
            if (!acceptsInput()) {
                suspendInput();
                var neutral = new FlightController.Frame(0, 0, 0, 0, assistance);
                if (isShip) {
                    setSpaceshipAxes(axes, neutral, 0, 0);
                    axes.retainShipFlight();
                }
                else if (rotor) helicopter.hold(axes);
                else axes.setAxes(0, 0, 0, 0, false);
                submitted = true;
                return true;
            }
            boolean looking = freeLook();
            if (!looking) lookYaw = lookPitch = 0;
            var frame = new FlightFrame(ctx, caps, axes, camera, dx, dy, looking || interrupted, lookYaw, lookPitch);
            dx = dy = 0;
            interrupted = false;
            if (isShip) {
                if (pendingCruise != null && !ctx.onGround() && ctx.instanceId().equals(pendingCruise.instance())
                        && canResumeCruise()) spaceship.resumeCruise(pendingCruise.target());
                spaceship.sample(frame);
                assistance = "MANUAL";
                hud = spaceship.hudState();
            } else if (rotor) {
                assistance = helicopter.sample(frame);
                hud = new RotorHud(assistance);
            } else {
                assistance = aircraft.sample(frame);
                hud = null;
            }
            previousPadView = padView;
            padView = isShip || "AIRPLANE".equals(caps.flightProfile()) ? padViewSource.get() : null;
            pendingCruise = null;
            owner = ctx.instanceId();
            submitted = true;
            return true;
        } finally {
            if (!submitted) onControlLost();
        }
    }

    public sealed interface HudState permits RotorHud, ShipHud {}
    public record RotorHud(String status) implements HudState {}
    public record ShipHud(ShipPilot.Output cursor, int launch, int landTicks, boolean fine,
                          boolean landing, boolean descending, boolean settling, boolean tether, boolean coasting, boolean unsupported) implements HudState {}

    public float shipFov() { return hud instanceof ShipHud && flying() ? spaceship.fov() : 0; }

    public HudState hudState() {
        if (hud == null || !flying()) return null;
        if (hud instanceof RotorHud) return settings.heliHud ? hud : null;
        return freeLook() || padView != null ? null : hud;
    }

    public void suspendInput() {
        pendingCruise = null;
        previousPadView = padView = null;
        if (hud instanceof ShipHud) hud = null;
        lookYaw = lookPitch = 0;
        dx = dy = 0;
        interrupted = true;
        spaceship.suspend();
        aircraft.reset();
    }

    // A focused menu may keep the existing lease, but cannot start a new one.
    public void releaseIfInvalid() {
        if (pendingCruise != null && !canResumeCruise()) pendingCruise = null;
        if (camera == null) return;
        var caps = FlyMeApi.currentControlCapabilities().orElse(null);
        if (!owns(caps) || (!acceptsInput() && !keepsCameraInMenu(caps))) {
            onControlLost();
        }
    }

    @Override public void onShipThrottleCut(boolean forward) {
        pendingCruise = null;
        spaceship.cutThrottle(forward);
    }

    private boolean canResumeCruise() {
        if (!acceptsInput() || !settings.spaceshipEnabled || !coastAvailable() || !spaceship.neutralTravel()) return false;
        var player = Minecraft.getInstance().player;
        var vehicle = player.getVehicle();
        int age = player.tickCount - pendingCruise.tick();
        return vehicle != null && !vehicle.isRemoved() && vehicle.getFirstPassenger() == player
                && vehicle.getId() == pendingCruise.vehicle() && age >= 0 && age <= MAX_COAST_GAP_TICKS
                && System.nanoTime() - pendingCruise.nanos() <= MAX_COAST_GAP_NANOS;
    }

    @Override public void onControlLost() {
        // A momentary telemetry expiry can interrupt coast as it returns to
        // cruise. Release the camera and all axes immediately. Only the set
        // point can survive, and only until the next fresh sample or timeout.
        if (owner != null) {
            pendingCruise = null;
            float target = spaceship.coastTarget();
            if (target > 0 && acceptsInput() && spaceship.neutralTravel()
                    && FlyMeApi.currentControlCapabilities().isEmpty()) {
                var player = Minecraft.getInstance().player;
                var vehicle = player.getVehicle();
                if (vehicle != null && vehicle.getFirstPassenger() == player) {
                    pendingCruise = new PendingCruise(owner, vehicle.getId(), player.tickCount, System.nanoTime(), target);
                }
            }
        }
        previousPadView = padView = null;
        hud = null;
        helicopter.reset();
        spaceship.reset();
        lookYaw = lookPitch = 0;
        CameraOverrideHandle previous = camera;
        camera = null;
        owner = assistance = null;
        dx = dy = 0;
        interrupted = false;
        aircraft.reset();
        if (previous != null) previous.close();
    }
}

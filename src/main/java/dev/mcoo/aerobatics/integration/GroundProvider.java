package dev.mcoo.aerobatics.integration;

import static dev.mcoo.aerobatics.integration.FlyMeCapabilities.Ground.*;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.RoadControl;
import dev.mcoo.aerobatics.input.PilotAxes;
import dev.mcoo.aerobatics.input.VehicleBindings;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

public final class GroundProvider implements GroundControlProvider {
    private static GroundProvider active;
    private String owner;
    private final GroundCamera camera = new GroundCamera();

    public static boolean rearView() {
        return active != null && active.camera.rearView() && ready() && active.settings.groundEnabled;
    }
    private static Supplier<Pedals> pad = () -> null;
    private final VehicleBindings.Ground keys;
    private final Settings settings;
    private final List<String> priority;
    private float gasKey, brakeKey, steering;
    private final RoadControl control = new RoadControl();
    public record Telemetry(int gear, int rpm, int redline, int interventions) {
        private static final Telemetry IDLE = new Telemetry(0, 0, 0, 0);
    }

    private Telemetry telemetry = Telemetry.IDLE;
    public static Telemetry telemetry() { return active == null ? Telemetry.IDLE : active.telemetry; }
    public static int interventions() { return telemetry().interventions(); }
    public static int rpm() { return telemetry().rpm(); }
    public static int redline() { return telemetry().redline(); }
    public static int gear() { return telemetry().gear(); }
    public static boolean owns(String id) { return active != null && id.equals(active.owner) && ready(); }

    private final float[] slipFeedback=new float[2];
    public static boolean supportsWheels() { return WHEELS; }
    public static boolean wheelsAvailable() {
        var player=Minecraft.getInstance().player;
        return WHEELS && player!=null && player.getVehicle()!=null
                && PreviewApi.available(player.getVehicle().getId());
    }
    public static boolean supportsTuning() { return HAS_TUNING; }

    public static String currentGroundProfile() {
        return FlyMeApi.currentGroundParams().map(GroundVehicleParams::groundProfile).orElse("");
    }

    public static boolean pausedCamera(Minecraft mc) {
        String owner = active == null ? null : active.owner;
        return owner != null && mc.isPaused() && mc.isWindowActive() && mc.player != null
                && mc.player.isPassenger() && AerobaticsClient.settings().groundEnabled
                && FlyMeApi.currentGroundStatus().filter(s -> owner.equals(s.instanceId())).isPresent();
    }
    public record Pedals(float drive, float reverse, float left, float right, boolean handbrake,
                         float lookX, float lookY, boolean rearView, boolean up, boolean down) {}
    public static void attach(Supplier<Pedals> source) { pad = source; }

    private GroundProvider(VehicleBindings.Ground keys, Settings settings) {
        this.keys = keys;
        this.settings = settings;
        priority = keys.all.stream().map(KeyMapping::getName).toList();
    }

    public static boolean register(VehicleBindings.Ground keys, Settings settings, String version) {
        return FlyMeApi.registerGroundControlProvider(new GroundProvider(keys, settings),
                ProviderMetadata.of(AerobaticsClient.MOD_ID, "Mcoo Like Jagger", version));
    }

    private static boolean ready() {
        var mc = Minecraft.getInstance();
        return mc.player != null && mc.player.isPassenger() && mc.isWindowActive() && !mc.isPaused()
                && mc.gui.screen() == null && mc.gui.overlay() == null;
    }

    public static boolean driving() {
        String owner = active == null ? null : active.owner;
        return owner != null && AerobaticsClient.settings().groundEnabled && ready()
                && FlyMeApi.currentGroundStatus().filter(s -> s.instanceId().equals(owner)).isPresent();
    }

    @Override public boolean isActive(GroundControlContext ctx) {
        return settings.groundEnabled && FlyMeApi.currentGroundStatus()
                .filter(s -> ctx.instanceId().equals(s.instanceId())).isPresent();
    }

    @Override public boolean sample(GroundControlContext ctx, GroundInputSink sink) {
        if (!sink.requestDrift()) return false;
        if (!ctx.instanceId().equals(owner)) {
            reset();
        }
        active = this;
        owner = ctx.instanceId();
        settings.selectCar(owner);
        if (!ready()) {
            gasKey = brakeKey = steering = 0;
            camera.suspend();
            sink.set(0, 0, false, false);
            return true;
        }
        Pedals p = pad.get();
        boolean w = keys.drive.isDown(), s = keys.reverse.isDown(), a = keys.steerLeft.isDown(), d = keys.steerRight.isDown();
        boolean padDrive = !w && !s && p != null && (p.drive() > .05f || p.reverse() > .05f);
        float stick = p == null ? 0 : p.left() - p.right();
        boolean padTurn = !a && !d && Math.abs(stick) > .08f;
        gasKey = padDrive || s && !w ? 0 : PilotAxes.step(gasKey, w ? 1 : 0, w, .2f);
        brakeKey = padDrive || w && !s ? 0 : PilotAxes.step(brakeKey, s ? 1 : 0, s, .34f);
        float slip = ctx.forwardSpeedMps() > 2 && Float.isFinite(ctx.driftAngleDeg()) ? ctx.driftAngleDeg() : 0;
        steering = padTurn ? 0 : PilotAxes.roadSteer(steering, a, d, slip, settings.counterAssist);
        float gas = padDrive ? p.drive() : gasKey;
        float pressure = padDrive ? p.reverse() : brakeKey;
        float steer = padTurn ? RoadControl.stick(stick,settings.groundCurve,slip,ctx.forwardSpeedMps()) : steering;
        boolean hand = keys.handbrake.isDown() || p != null && p.handbrake();
        float spin=-1, skid=-1;
        if (WHEELS && (settings.roadAbs || settings.roadTcs)) {
            var vehicle=Minecraft.getInstance().player.getVehicle();
            slipFeedback[0]=slipFeedback[1]=-1;
            if(vehicle!=null) PreviewApi.readSlip(vehicle.getId(),slipFeedback);
            spin=slipFeedback[0]; skid=slipFeedback[1];
        }
        var params=FlyMeApi.currentGroundParams().orElse(null);
        float top=params==null ? 0 : params.maxForwardSpeed();
        // Official builds send the effective, already tuned limit.
        if (params!=null && HAS_TUNING && HAS_BOUNDS) {
            var b=params.tuningBounds();
            top=Math.min(80,top*(1+.22f*Math.clamp((float)settings.groundGear,b.gearMin(),b.gearMax())));
        }
        control.step(settings,ctx.groundProfile(),top,ctx.forwardSpeedMps(),slip,ctx.onGround(),
                gas,pressure,steer,hand,keys.shiftUp.isDown() || p!=null && p.up(),keys.shiftDown.isDown() || p!=null && p.down(),spin,skid);
        int currentGear=ctx.reversing() ? -1 : control.rpm==0 ? 0 : control.gear();
        int redline=control.redline();
        int rpm=control.rpm;
        if (params!=null && ctx.reversing() && params.maxReverseSpeed()>0)
            rpm=Math.clamp(Math.round(-ctx.forwardSpeedMps()/params.maxReverseSpeed()*redline),900,redline);
        if (ctx.launchCharge()>0) rpm=Math.max(rpm,Math.round(ctx.launchCharge()*redline));
        if (!ctx.powerAvailable()) rpm=0;
        int interventions=(control.abs?1:0)|(control.tcs?2:0)|(control.esc?4:0)|(control.counter?8:0);
        telemetry = new Telemetry(currentGear, rpm, redline, interventions);
        gas=control.gas; pressure=control.pressure; steer=control.steering;
        float throttle=gas>.05f ? gas : -pressure;
        boolean brake=gas>.05f && pressure>.05f && (!HAS_PEDALS || !sink.setBrakePressure(pressure));
        camera.update(ctx, settings, p, slip);
        if (HAS_TUNING) {
            if (DRIVE) PreviewApi.differential(sink,(float)settings.frontBias,
                    (float)settings.powerLock,(float)settings.coastLock);
            PreviewApi.tune(sink,(float)settings.groundGear, (float)settings.groundDrift,
                    (float)settings.groundBrake, (float)settings.groundSuspension, (float)settings.groundSteering);
        }
        sink.set(brake ? 0 : throttle, steer, brake, hand);
        return true;
    }

    @Override public List<String> priorityKeyMappings() { return driving() ? priority : List.of(); }

    private void reset() {
        control.reset();
        telemetry = Telemetry.IDLE;
        gasKey = brakeKey = steering = 0;
        camera.release();
    }

    @Override public void onControlLost() {
        if (active == this) active = null;
        owner = null;
        reset();
    }
}

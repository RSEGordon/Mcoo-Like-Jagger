package dev.mcoo.aerobatics.integration;

import static dev.mcoo.aerobatics.integration.FlyMeCapabilities.Ground.*;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.RoadGripSimulation;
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
    /** Small slide-only coast drag, kept out of straight-line lift-off. */
    private float slideCoastBrake;
    private boolean spinRecoveryLatched;
    private int spinRecoveryClearTicks;
    private final RoadControl control = new RoadControl();
    private final RoadGripSimulation gripSimulation = new RoadGripSimulation();
    public record Telemetry(int gear, int rpm, int redline, int interventions, Boolean serverSpin, boolean wheelFrame) {
        private static final Telemetry IDLE = new Telemetry(0, 0, 0, 0, null, false);
    }

    private Telemetry telemetry = Telemetry.IDLE;
    public static Telemetry telemetry() { return active == null ? Telemetry.IDLE : active.telemetry; }
    public static int interventions() { return telemetry().interventions(); }
    public static int rpm() { return telemetry().rpm(); }
    public static int redline() { return telemetry().redline(); }
    public static int gear() { return telemetry().gear(); }
    public static boolean owns(String id) { return active != null && id.equals(active.owner) && ready(); }

    public static boolean supportsWheels() { return WHEELS; }
    public static boolean wheelsAvailable() {
        var player=Minecraft.getInstance().player;
        return WHEELS && player!=null && player.getVehicle()!=null
                && FlyMeApi.getGroundWheelTelemetry(player.getVehicle().getId(), 1).isPresent();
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
                         float lookX, float lookY, boolean rearView, boolean up, boolean down, boolean footbrake) {}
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
        if (!ctx.instanceId().equals(owner)) {
            reset();
        }
        active = this;
        owner = ctx.instanceId();
        settings.selectCar(owner);
        if (!ready()) {
            telemetry = Telemetry.IDLE;
            control.sampleWheels(Float.NaN,0);
            control.footBrake(false, 0);
            gasKey = brakeKey = steering = control.steering = 0;
            slideCoastBrake = 0;
            spinRecoveryLatched = false;
            spinRecoveryClearTicks = 0;
            gripSimulation.reset();
            camera.suspend();
            sink.set(0, 0, false, false);
            return true;
        }
        Pedals p = pad.get();
        boolean w = keys.drive.isDown(), s = keys.reverse.isDown(), a = keys.steerLeft.isDown(), d = keys.steerRight.isDown();
        boolean foot = keys.footbrake.isDown() || p != null && p.footbrake();
        boolean padDrive = !w && !s && p != null && (p.drive() > .05f || p.reverse() > .05f);
        float stick = p == null ? 0 : p.left() - p.right();
        boolean padTurn = !a && !d && Math.abs(stick) > .08f;
        gasKey = padDrive || s && !w ? 0 : PilotAxes.step(gasKey, w ? 1 : 0, w, .2f);
        brakeKey = foot || padDrive || w && !s ? 0 : PilotAxes.step(brakeKey, s ? 1 : 0, s, .34f);
        // forwardSpeedMps is only the chassis-forward projection. A car can still be moving
        // quickly while that projection is near zero during a sideways slide.
        float planarSpeed = (float)(Math.hypot(ctx.vx(), ctx.vz()) * 20.0);
        float slip = planarSpeed > 2 && Float.isFinite(ctx.driftAngleDeg()) ? ctx.driftAngleDeg() : 0;
        steering = padTurn ? 0 : PilotAxes.roadSteer(steering, a, d, slip);
        float footPressure = control.footBrake(foot, planarSpeed);
        boolean movingFoot = foot && planarSpeed >= 1.2f;
        float gas = movingFoot ? 0 : padDrive ? p.drive() : gasKey;
        float pressure = foot ? footPressure : padDrive ? p.reverse() : brakeKey;
        float steer = padTurn ? RoadControl.stick(stick,settings.groundCurve,slip,planarSpeed) : steering;
        boolean hand = keys.handbrake.isDown() || p != null && p.handbrake();
        var vehicle = Minecraft.getInstance().player.getVehicle();
        var wheelFrame = WHEELS && vehicle != null
                ? FlyMeApi.getGroundWheelTelemetry(vehicle.getId(), 1).orElse(null) : null;
        var feedback = WheelFeedback.from(wheelFrame);
        var axles = WheelFeedback.axles(wheelFrame);
        var params=FlyMeApi.currentGroundParams().orElse(null);
        float top=params==null ? 0 : params.maxForwardSpeed();
        // Official builds send the effective, already tuned limit.
        if (params!=null && HAS_TUNING && HAS_BOUNDS) {
            var b=params.tuningBounds();
            top=Math.min(80,top*(1+.22f*Math.clamp((float)settings.groundGear,b.gearMin(),b.gearMax())));
        }
        // The wheel channel can briefly be absent while the chassis is already in a
        // server-authoritative drift. Keep using the ground status as the source of truth so
        // that a lost attitude does not send the input back through the normal GRIP path.
        var status = FlyMeApi.currentGroundStatus()
                .filter(vehicleStatus -> owner.equals(vehicleStatus.instanceId()))
                .orElse(null);
        boolean statusDrifting = status != null && status.drifting();
        // HiOre exposes actual lateral drift and the wheel solver's SPIN flag
        // separately. Do not promote every drift frame into the SPIN gearbox path.
        boolean serverSpin = Boolean.TRUE.equals(feedback.serverSpin());
        if (status!=null && params!=null && owner.equals(status.instanceId()) && owner.equals(params.instanceId()))
            control.sampleWheels(status.wheelSpinDeg(),params.wheelRadius());
        else control.sampleWheels(Float.NaN,0);
        var grip = gripSimulation.step(new RoadGripSimulation.Input(
                ctx.forwardSpeedMps(), planarSpeed, slip, axles.yawRateDegPerSec(),
                params == null ? Float.NaN : params.wheelbase(),
                axles.frontSpin(), axles.rearSpin(), axles.frontSkid(), axles.rearSkid(),
                serverSpin, statusDrifting, ctx.onGround(), hand, .05f));
        boolean driveRequested = gas > .05f;
        // HiOre 26.80.155 owns the combined-slip recovery budget. Do not apply a
        // second client-side torque ramp on top of its per-wheel solver. The flag
        // below is only used by our display-side transmission model to permit a
        // low-speed downshift during either a drift or a real SPIN.
        boolean lowSpeedDrift = driveRequested && !foot && !hand
                && (serverSpin || statusDrifting || grip.rearSliding());
        boolean slideCoast = !foot && !hand && !driveRequested && pressure <= .05f
                && planarSpeed > .5f
                && (Math.abs(slip) > 8f || Boolean.TRUE.equals(feedback.serverSpin()));
        slideCoastBrake = slideCoast ? Math.min(.6f, slideCoastBrake + .06f)
                : Math.max(0f, slideCoastBrake - .12f);
        control.step(settings,ctx.groundProfile(),top,ctx.forwardSpeedMps(),planarSpeed,slip,ctx.onGround(),
                gas,pressure,steer,hand,keys.shiftUp.isDown() || p!=null && p.up(),keys.shiftDown.isDown() || p!=null && p.down(),
                feedback.spin(),feedback.skid(),serverSpin,lowSpeedDrift);
        int currentGear=ctx.reversing() ? -1 : control.rpm==0 ? 0 : control.gear();
        int redline=control.redline();
        int rpm=control.rpm;
        if (params!=null && ctx.reversing() && params.maxReverseSpeed()>0)
            rpm=Math.clamp(Math.round(-ctx.forwardSpeedMps()/params.maxReverseSpeed()*redline),900,redline);
        if (ctx.launchCharge()>0) rpm=Math.max(rpm,Math.round(ctx.launchCharge()*redline));
        if (!ctx.powerAvailable()) rpm=0;
        gas=control.gas; pressure=control.pressure; steer=control.steering;
        // Keep braking on FlyMe's normal grip path. W must still enter the dynamic channel
        // before the first wheel frame exists, otherwise a power slide can never start. Once
        // HiOre reports its real SPIN state, the request is released for server recovery.
        boolean brakingOnly = foot || pressure > .05f && !driveRequested && !hand;
        boolean driveSlide = driveRequested && !foot
                && (Math.abs(slip) > 8f || feedback.spin() > .05f || feedback.skid() > .05f
                || statusDrifting || grip.rearSliding());
        // Once HiOre has entered its real SPIN state, release the drift request so
        // its server-side spin-recovery traction budget can run. Holding handbrake
        // remains an explicit request to keep the rotation going.
        if (serverSpin && !hand) {
            spinRecoveryLatched = true;
            spinRecoveryClearTicks = 0;
        } else if (spinRecoveryLatched && !hand) {
            if (!statusDrifting && !grip.rearSliding() && Math.abs(slip) < 10f && !serverSpin)
                spinRecoveryClearTicks++;
            else spinRecoveryClearTicks = 0;
            if (spinRecoveryClearTicks >= 8) spinRecoveryLatched = false;
        } else if (hand) {
            spinRecoveryLatched = false;
            spinRecoveryClearTicks = 0;
        }
        boolean spinRecovery = !hand && !brakingOnly && (serverSpin || spinRecoveryLatched);
        boolean dynamic = hand || !spinRecovery && !brakingOnly && (driveRequested || statusDrifting || driveSlide);
        if (dynamic) sink.requestDrift();
        // A dedicated foot brake never sends reverse throttle. FlyMe launch control
        // requires positive throttle + brake=true and zero analog pedal pressure.
        boolean overlap = !foot && gas > .05f && pressure > .05f;
        boolean fallback = overlap && (!dynamic || !HAS_PEDALS || !sink.setBrakePressure(pressure));
        // The boolean pedal overrides analog pressure. Only use it for launch and legacy fallback.
        boolean modulated = movingFoot && dynamic && HAS_PEDALS && sink.setBrakePressure(pressure);
        boolean absApplied = control.abs && (foot ? modulated : !fallback);
        int interventions=(absApplied?1:0)|(control.tcs?2:0)|(control.esc?4:0)|(control.counter?8:0);
        telemetry = new Telemetry(currentGear, rpm, redline, interventions, serverSpin, feedback.skid() >= 0);
        float throttle = fallback ? 0 : foot || gas > .05f ? gas
                : -(pressure + (slideCoast ? slideCoastBrake : 0));
        camera.update(ctx, settings, p, slip);
        if (HAS_TUNING) {
            if (DRIVE) PreviewApi.differential(sink,(float)settings.frontBias,
                    (float)settings.powerLock,(float)settings.coastLock);
            PreviewApi.tune(sink,(float)settings.groundGear, (float)settings.groundDrift,
                    (float)settings.groundBrake, (float)settings.groundSuspension, (float)settings.groundSteering);
        }
        sink.set(throttle, steer, (foot && !modulated) || fallback, hand);
        return true;
    }

    @Override public List<String> priorityKeyMappings() { return driving() ? priority : List.of(); }

    private void reset() {
        control.reset();
        telemetry = Telemetry.IDLE;
        gasKey = brakeKey = steering = 0;
        slideCoastBrake = 0;
        spinRecoveryLatched = false;
        spinRecoveryClearTicks = 0;
        gripSimulation.reset();
        camera.release();
    }

    @Override public void onControlLost() {
        if (active == this) active = null;
        owner = null;
        reset();
    }
}

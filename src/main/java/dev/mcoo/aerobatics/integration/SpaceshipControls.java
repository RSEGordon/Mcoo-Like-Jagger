package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.FlightController;
import dev.mcoo.aerobatics.control.ShipPilot;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.input.VehicleBindings;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import static dev.mcoo.aerobatics.integration.FlyMeCapabilities.*;

final class SpaceshipControls {
    private final ShipPilot ship = new ShipPilot();
    private final VehicleBindings.Ship star;
    private final Settings settings;
    private ShipPilot.Output cursor;
    private static final int LAND_HOLD = ShipPilot.CONFIRM_TICKS;
    private int landTicks;
    private boolean landing, descending;
    private boolean waitDriveRelease, waitBankRelease;
    private boolean fine, coasting, unsupported;
    private int coastWindow;

    SpaceshipControls(Settings settings, VehicleBindings.Ship star) {
        this.settings = settings;
        this.star = star;
    }

    public void togglePrecision() {
        fine = !fine;
        waitDriveRelease |= star.thrust.isDown() || star.brake.isDown();
        waitBankRelease |= star.bankLeft.isDown() || star.bankRight.isDown();
    }

    private static float pair(KeyMapping plus, KeyMapping minus, float analog) {
        boolean a = plus.isDown(), b = minus.isDown();
        return a || b ? Boolean.compare(a,b) : analog;
    }

    void sample(FlightFrame frame) {
        var ctx = frame.context();
        var caps = frame.capabilities();
        var axes = frame.axes();
        boolean observing = frame.observing();
        double dx = frame.dx(), dy = frame.dy();
        var camera = frame.camera();
        var p = PadInput.current();
        float drive = pair(star.thrust, star.brake, p == null ? 0 : p.longitudinal(0));
        float lift = pair(star.rise, star.sink, p == null ? 0 : p.vertical());
        float bank = pair(star.bankRight, star.bankLeft, p == null ? 0 : p.right()-p.left());
        float slide = p == null ? 0 : p.lateralRight()-p.lateralLeft();
        var extra = p == null ? ShipView.IDLE : viewSource.get();
        waitDriveRelease = (fine || waitDriveRelease) && (star.thrust.isDown() || star.brake.isDown());
        waitBankRelease = (fine || waitBankRelease) && (star.bankLeft.isDown() || star.bankRight.isDown());
        float fineX = extra.slide(), fineY = extra.lift();
        if (fine && (waitDriveRelease || waitBankRelease)) {
            float x = pair(star.bankRight, star.bankLeft, 0), y = pair(star.thrust, star.brake, 0);
            float scale = .35f / (float)Math.max(1,Math.hypot(x,y));
            fineX = x*scale;
            fineY = y*scale;
        }
        if (waitDriveRelease) drive = 0;
        if (waitBankRelease) bank = 0;
        if (lift == 0) lift = fineY;
        if (slide == 0) slide = fineX;
        boolean boost = !ctx.onGround() && (star.boost.isDown() || extra.boost()) && drive >= 0;
        if (ctx.onGround()) slide = 0;
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        float tilt = p == null ? 0 : PadInput.shape(p.down()-p.up(),settings.stickCurve);
        float turn = p == null ? 0 : p.yaw(settings.stickCurve);
        double speed = Math.sqrt(ctx.velocityX()*ctx.velocityX()+ctx.velocityY()*ctx.velocityY()+ctx.velocityZ()*ctx.velocityZ())*20;
        boolean rise = star.rise.isDown() || p != null && p.increase() > .05f || fineY > .05f;
        double agl = Double.NaN;
        double upY = Math.cos(Math.toRadians(ctx.pitch())) * Math.cos(Math.toRadians(ctx.roll()));
        if (!ctx.onGround() && !rise && settings.landingHeight > 0
                && (landing || lift < -.5f && upY >= Math.cos(Math.toRadians(30)))) {
            var params = FlyMeApi.currentVehicleFlightParams().orElse(null);
            if (params != null && ctx.instanceId().equals(params.instanceId())) agl = params.agl();
        }
        if (!Double.isFinite(agl) || agl < 0 || agl > settings.landingHeight + (landing ? 2 : 0)) {
            if (landing) ship.reset();
            landing = descending = false;
            landTicks = 0;
        } else if (!landing && ++landTicks >= LAND_HOLD) {
            landing = true;
            ship.reset();
        }
        boolean request = !ctx.onGround() && !landing && landTicks==0 && !boost
                && (star.coast.isDown() || extra.coast()) && Math.abs(drive)<=.05f && lift==0 && slide==0;
        coasting = request && coastAvailable();
        unsupported = request && !coasting;
        if (landing) {
            var attitude = FlightController.levelBody(ctx,caps,0,0,0);
            boolean level = upY > Math.cos(Math.toRadians(1))
                    && Math.abs(attitude.pitch()) < .25f && Math.abs(attitude.roll()) < .25f;
            float sink = ship.landingLift(agl,level,Math.hypot(ctx.velocityX(),ctx.velocityZ())*20,ctx.velocityY()*20);
            descending = sink < 0;
            cursor = new ShipPilot.Output(0,sink,0,attitude.pitch(),attitude.roll(),0,0,0,0);
            slide = 0;
            boost = false;
        } else {
            if (landTicks > 0) lift = Math.max(lift, -(float)Math.clamp(agl * .05, .04, .12));
            cursor = ship.sample(ctx.onGround(),ctx.roll(),ctx.pitch(),drive,lift,turn,tilt,bank,
                    dx*settings.shipSensitivity, dy*settings.shipSensitivity*(settings.shipTether || Minecraft.getInstance().options.invertMouseY().get()?1:-1),
                    settings.shipTether,settings.shipBank,settings.shipLevel,boost,observing,speed,
                    forwardSpeed(ctx));
            if (settings.shipBank) cursor = ship.coordinate(cursor,ctx.roll(),ctx.pitch(),caps.yawRate(),caps.pitchRate());
        }
        coasting &= cursor.lift()==0;
        // Keep only the forward set point during coast and its first second
        // of braking back toward the new heading. Never remember boost.
        if (coasting) coastWindow = 20;
        else if (coastWindow > 0) coastWindow--;
        if (ctx.onGround() || landing || fine || boost || Math.abs(drive) > .05f
                || lift != 0 || slide != 0 || cursor.drive() <= 0) coastWindow = 0;
        setSpaceshipAxes(axes,new FlightController.Frame(cursor.lift(),cursor.yaw(),cursor.pitch(),cursor.roll(),"MANUAL"),
                coasting ? 0 : cursor.drive(),slide);
        if (coasting) coast(axes);
        if (!descending) axes.retainShipFlight();
        axes.setShipProgram(ship.program(landTicks,descending,agl));
        if (SHIP_CAMERA) {
            if (boost && cursor.drive() > 0) axes.boostSpaceship();
            float x = extra.x(), y = extra.y();
            boolean looking = Math.hypot(x,y) > .08;
            float kick = settings.shipMotion ? ship.cameraKick() * (first ? .55f : 1f) : 0;
            camera.setShipLook(observing ? frame.lookYaw() : looking ? x*145 : 0,
                    observing ? frame.lookPitch() : looking ? y*65 : kick + (first || !settings.shipMotion ? 0 : cursor.lagY()));
            camera.setThirdPersonOffset((float)settings.cameraRight,(float)settings.cameraUp,
                    (float)settings.cameraDistance + (settings.shipMotion ? cursor.distance() : 0));
        }
    }

    private static double forwardSpeed(dev.flymetothemcoo.api.FlightSimContext ctx) {
        double yaw=Math.toRadians(ctx.yaw()), pitch=Math.toRadians(ctx.pitch());
        return 20*((ctx.velocityZ()*Math.cos(yaw)-ctx.velocityX()*Math.sin(yaw))*Math.cos(pitch)
                -ctx.velocityY()*Math.sin(pitch));
    }

    public record ShipView(float x,float y,boolean boost,boolean coast,float slide,float lift) {
        public static final ShipView IDLE = new ShipView(0,0,false,false,0,0);
    }
    static java.util.function.Supplier<ShipView> viewSource = () -> ShipView.IDLE;

    FlightProvider.ShipHud hudState() {
        return new FlightProvider.ShipHud(cursor, ship.takeoffTicks(), landTicks, fine, landing,
                descending, ship.settling(), settings.shipHud && settings.shipTether,coasting,unsupported);
    }

    float fov() { return settings.shipFov && !landing ? ship.fov() : 0; }

    float coastTarget() {
        return coastWindow > 0 && cursor != null ? cursor.drive() : 0;
    }

    boolean neutralTravel() {
        if (star.thrust.isDown() || star.brake.isDown() || star.boost.isDown() || star.rise.isDown()
                || star.sink.isDown() || star.translateMode.isDown()) return false;
        var pad = PadInput.current();
        if (pad == null) return true;
        var view = viewSource.get();
        // Opposing triggers are still an intervention even when their net value is zero.
        return !view.boost() && view.lift() == 0 && view.slide() == 0
                && pad.forward() <= .05f && pad.backward() <= .05f
                && pad.increase() < .025f && pad.decrease() < .025f
                && pad.lateralLeft() == 0 && pad.lateralRight() == 0;
    }

    void resumeCruise(float target) { ship.restoreForwardCruise(target); }

    void cutThrottle(boolean forward) {
        coastWindow = 0;
        ship.cutThrottle(forward);
    }

    void suspend() {
        coastWindow = 0;
        coasting = unsupported = fine = landing = descending = false;
        landTicks = 0;
        ship.reset();
        cursor = null;
    }

    void reset() {
        suspend();
        waitDriveRelease = waitBankRelease = false;
    }
}

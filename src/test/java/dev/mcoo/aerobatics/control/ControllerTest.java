package dev.mcoo.aerobatics.control;

import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.VehicleFlightParams;
import dev.mcoo.aerobatics.control.FlightController.Frame;
import dev.mcoo.aerobatics.control.FlightController.Input;

/** Pure public-API checks. No Fabric client, test engine or assertions flag needed. */
public final class ControllerTest {
    private static final Input IDLE = new Input(0, 0, 0, 0, false);
    private static final FlightControlCapabilities PLANE = caps("AIRPLANE", true);
    private static final FlightControlCapabilities HELI = caps("HELICOPTER", true);
    private static final FlightControlCapabilities GYRO = caps("ROTORCRAFT", true);
    private static int scenarios;

    public static void main(String[] args) {
        supportedProfiles();
        manualAndBounds();
        keyPairs();
        headingAcrossNorth();
        headingReversal();
        stoppedMouseDropsHeading();
        mousePitch();
        delayedHeading();
        resetAndFreeLook();
        trimAndInversion();
        planePitchBand();
        fixedWingInertia();
        gradualRecovery();
        rotorSafety();
        hoverHeadingAndRecapture();
        lostAuthority();
        shipReversal();
        shipTetherLook();
        shipSpeedFeel();
        shipAssists();
        directMouse();
        boostCamera();
        shipLaunch();
        programStages();
        wallCut();
        resumeCoast();
        shipLanding();
        heliSemiSim();
        heliRelease();
        heliRecovery();
        System.out.println("ControllerTest: " + scenarios + " scenarios passed");
    }

    private static float shipRoll(ShipPilot pilot, float input) {
        return pilot.sample(false,0,0,0,0,0,0,input,0,0,false,true,false,false,0).roll();
    }

    private static ShipPilot.Output parked(ShipPilot ship, float rise) {
        return ship.sample(true,0,0,1,rise,0,0,0,0,0,false,true,true,false,0);
    }

    private static void heliSemiSim() {
        var s = new dev.mcoo.aerobatics.config.Settings();
        var pilot = new HeliPilot();
        var rotor = new dev.flymetothemcoo.api.RotorStatus(1,.75f,.75f,.75f,.75f,0,0,0,true,false);
        var caps = new FlightControlCapabilities("id","HELICOPTER",true,2.15f,1.5f,2.5f,180,180,true);
        // Enter hover and translate/climb without exiting hover.
        var f = pilot.sample(attitude(0,0,0),caps,rotor,s,0,0,0,0,0,0,true,false,false);
        check(pilot.hovering() && "HOVER".equals(f.status()),"enter hover");
        f = pilot.sample(attitude(0,0,0),caps,rotor,s,1,0,.6f,.5f,0,0,false,false,false);
        check(pilot.hovering() && f.throttle()>.85f && f.pitch()>0 && f.roll()>0,"hover nudge stays in hover");
        // Exit hover by toggling again: collective hands off cleanly at hover trim (0.75).
        f = pilot.sample(attitude(0,0,0),caps,rotor,s,0,0,0,0,0,0,true,false,false);
        check(!pilot.hovering() && Math.abs(f.throttle()-.75f)<.001f,"toggle exits hover at level trim");
        // Coordinated turn when banked in forward flight; SAS eases both axes back to level.
        var banked = new FlightSimContext("demo","id",0,80,0,0,0,.6,0,15,25,10,20,20,20,false,0,false);
        for(int i=0;i<8;i++) f = pilot.sample(banked,caps,rotor,s,0,0,0,0,0,0,false,false,false);
        check(f.yaw()>.05f,"coordinated turn yaw into right bank");
        check(f.roll()<0 && f.pitch()<0,"SAS eases both axes back to level");
        // Briefly leave the pilot room to continue a steep maneuver.
        pilot.reset();
        var inverted = attitude(0,0,120);
        for(int i=0;i<10;i++) f = pilot.sample(inverted,caps,rotor,s,0,0,0,0,0,0,false,false,false);
        check(f.roll()==0,"brief hands-off aerobatic window");
        scenarios++;
    }

    private static void heliRelease() {
        var s = new dev.mcoo.aerobatics.config.Settings();
        var pilot = new HeliPilot();
        var caps = new FlightControlCapabilities("id","HELICOPTER",true,2.15f,1.5f,2.5f,180,180,true);
        for (int sign : new int[] {-1, 1}) {
            for (int angle : new int[] {7, 8, 9, 49, 50, 51}) {
                pilot.reset();
                var c = attitude(0, angle*sign, 0);
                float last = 0;
                for (int i=0; i<9; i++) {
                    var f = pilot.sample(c,caps,null,s,0,0,0,0,0,0,false,false,false);
                    check(f.pitch()*sign <= last && f.roll()==0 && f.throttle()==.75f,
                            "smooth hands-off correction at " + angle);
                    last = f.pitch()*sign;
                }
                check(last < -.1f, "correction starts on both sides of the old thresholds");
            }
        }
        pilot.reset();
        var flat = attitude(0,0,0);
        for (int i=0; i<12; i++) pilot.sample(flat,caps,null,s,0,0,1,1,0,0,false,false,false);
        var coast = pilot.sample(flat,caps,null,s,0,0,0,0,0,0,false,false,false);
        check(coast.roll()>.5 && coast.pitch()>.5, "release retains brief rotation");
        var reverse = pilot.sample(flat,caps,null,s,0,0,-1,-1,0,0,false,false,false);
        check(reverse.roll()<0 && reverse.pitch()<0, "opposite cyclic arrests rotation");
        scenarios++;
    }

    private static void heliRecovery() {
        var s = new dev.mcoo.aerobatics.config.Settings();
        var pilot = new HeliPilot();
        var caps = new FlightControlCapabilities("id","HELICOPTER",true,2.15f,1.5f,2.5f,180,180,true);
        var rotor = new dev.flymetothemcoo.api.RotorStatus(1,.75f,.75f,.75f,.75f,0,0,0,true,false);
        for (int sign : new int[]{-1,1}) {
            for (double height : new double[]{2, 100, Double.NaN}) {
                pilot.reset();
                for (int i=0;i<10;i++) {
                    pilot.sample(attitude(0,0,sign*(105+2.5f*i)),caps,rotor,s,0,0,0,sign,0,0,false,false,false,height);
                }
                for (int i=0;i<20;i++) {
                    var f=pilot.sample(attitude(0,0,sign*130),caps,rotor,s,0,0,0,0,0,0,false,false,false,height);
                    if (i==2) check(height==2 ? f.roll()*sign<0 : f.roll()*sign>.6, "terrain shortens coast");
                    if (i==19) check(height==2 ? f.roll()*sign<0 : f.roll()*sign>0, "recovery direction");
                }
                var reverse=pilot.sample(attitude(0,0,sign*150),caps,rotor,s,0,0,0,-sign,0,0,false,false,false,height);
                check(reverse.roll()*sign<0,"manual roll overrides recovery");
            }
            pilot.reset();
            for(int i=0;i<22;i++) {
                var f=pilot.sample(attitude(0,0,sign*170),caps,rotor,s,0,0,0,0,0,0,false,false,false);
                if(i==21) check(f.roll()*sign<0,"slow inversion takes short path");
            }
        }
        pilot.reset();
        // Same 40-block clearance, but a fast descent shortens the hands-off window.
        for (double vy : new double[]{0,-.8}) {
            pilot.reset();
            var banked=new FlightSimContext("demo","id",0,80,0,0,vy,0,0,0,90,10,20,20,20,false,0,false);
            for(int i=0;i<5;i++) {
                var f=pilot.sample(banked,caps,rotor,s,0,0,0,0,0,0,false,false,false,40);
                if(i==4) check(vy==0 ? f.roll()==0 : f.roll()<0,"closing speed advances recovery");
            }
        }
        pilot.reset();
        var x=pilot.sample(attitude(0,0,160),caps,rotor,s,0,0,0,0,0,0,false,true,false);
        check(x.throttle()==0 && x.roll()<0 && x.status().equals("LEVEL"),"unload inverted rotor");
        var falling=new FlightSimContext("demo","id",0,80,0,0,-.3,0,0,0,30,10,20,20,20,false,0,false);
        x=pilot.sample(falling,caps,rotor,s,0,0,0,0,0,0,false,false,false);
        check(x.throttle()>.95 && !pilot.hovering(),"brake descent once upright");
        x=pilot.sample(attitude(0,0,0),caps,rotor,s,0,0,0,0,0,0,false,false,false);
        check(pilot.hovering() && x.throttle()==.75f,"recover to hover");
        pilot.reset();
        pilot.sample(attitude(0,0,160),caps,rotor,s,0,0,0,0,0,0,false,true,false);
        x=pilot.sample(attitude(0,0,140),caps,rotor,s,0,0,0,1,0,0,false,true,false);
        check(x.status().equals("MANUAL") && x.throttle()==.75f && x.roll()>0,"override held rescue");
        scenarios++;
    }

    private static void shipLanding() {
        var ship = new ShipPilot();
        for (int i=0;i<14;i++) check(ship.landingLift(8,true,0,0)==0,"hold position");
        check(ship.landingLift(8,true,0,-1)==0 && !ship.settling(),"vertical drift restarts hold");
        for (int i=0;i<15;i++) check(ship.landingLift(8,true,0,0)==0,"continuous stable hold");
        float first = ship.landingLift(8,true,0,0);
        check(first<0 && first>-.02f,"gentle start");
        for (int i=0;i<20;i++) ship.landingLift(8,true,0,-1);
        check(ship.landingLift(8,true,0,-2)==-.28f && ship.landingLift(.3,true,0,-1)==-.05f,"flare near ground");
        check(ship.landingLift(1,false,0,0)==0 && ship.landingLift(1,true,.8,0)==0,"interrupt unstable approach");
        scenarios++;
    }

    private static float driveShip(ShipPilot ship,float power,boolean boost) {
        return ship.sample(false,0,0,power,0,0,0,0,0,0,false,true,boost,false,0).drive();
    }

    private static void resumeCoast() {
        var ship = new ShipPilot();
        for (float target : new float[]{Float.NaN, Float.POSITIVE_INFINITY, -1, 0, 1.1f}) {
            ship.restoreForwardCruise(target);
            check(driveShip(ship, 0, false) == 0, "invalid or reverse set point");
        }
        ship.restoreForwardCruise(.4f);
        ship.restoreForwardCruise(1);
        check(driveShip(ship, 0, false) == .4f, "retain fractional cruise without overriding a new target");
        ship.cutThrottle(true);
        ship.restoreForwardCruise(.4f);
        check(driveShip(ship, 0, false) == 0, "cannot resume after wall cut");
        ship.restoreForwardCruise(.4f);
        ship.reset();
        check(driveShip(ship, 0, false) == 0, "reset clears restored cruise");
        scenarios++;
    }

    private static void wallCut() {
        for (int sign : new int[]{1,-1}) {
            var ship = new ShipPilot();
            for(int i=0;i<30;i++) driveShip(ship,sign,false);
            ship.cutThrottle(sign>0);
            for(int i=0;i<10;i++) check(driveShip(ship,sign,sign>0)==0,"held thrust blocked after impact");
            check(driveShip(ship,0,false)==0 && driveShip(ship,sign,false)*sign>0,"release re-arms thrust");
            ship.cutThrottle(sign>0);
            check(driveShip(ship,-sign,false)*sign<0,"immediate retreat");
        }
        scenarios++;
    }

    private static void programStages() {
        var ship = new ShipPilot();
        parked(ship,1);
        check(ship.program(0,false,0).isTakingOff(),"launch confirmation visible");
        parked(ship,0);
        check(!ship.program(0,false,0).isTakingOff(),"cancel confirmation");
        for(int i=0;i<10;i++) parked(ship,1);
        shipRoll(ship,0);
        check(ship.program(0,false,0).takeoffProgress()>.4f,"launch continues airborne");
        ship.reset();
        check(ship.program(5,false,8).isLanding(),"landing confirmation visible");
        ship.landingLift(8,true,0,0);
        check(ship.program(10,false,8).landingProgress()>.2f,"stable hold visible");
        ship.program(10,true,8);
        check(Math.abs(ship.program(10,true,4).landingProgress()-.7f)<.001,"descent uses relative height");
        ship.reset();
        check(ship.program(0,false,0).landingProgress()==0,"cleared after release");
        scenarios++;
    }

    private static void shipLaunch() {
        var ship = new ShipPilot();
        for (int n=0;n<2;n++) {
            check(parked(ship,0).lift()==0 && ship.takeoffTicks()==0,"release cancels launch");
            for (int i=0;i<9;i++) {
                var frame = parked(ship,1);
                check(frame.lift()==0 && frame.drive()==0,"no premature launch even with boost");
            }
        }
        check(parked(ship,1).lift()>0 && parked(ship,0).lift()>0,"confirmed launch continues after release");
        shipRoll(ship,0);
        check(parked(ship,0).lift()==0,"landing clears lift");
        scenarios++;
    }

    private static void boostCamera() {
        var ship = new ShipPilot();
        float distance = 0;
        for(int i=0;i<80;i++) {
            boolean boost = i>=40 && i<50;
            float next = ship.sample(false,0,0,0,0,0,0,0,0,0,false,true,boost,false,45).distance();
            if(i==40) check(ship.cameraKick()>0 && ship.cameraKick()<.6f,"mild boost kick");
            if(i==49) check(next>4.2f && ship.cameraKick()==0,"visible pullback without sustained shake");
            if(i>=50) check(next<=distance && next>=1,"smooth return");
            distance = next;
        }
        check(distance<1.03f,"return to cruise distance");
        scenarios++;
    }

    private static ShipPilot.Output mouse(ShipPilot ship,double delta) {
        return ship.sample(false,0,0,0,0,0,0,0,delta,-delta,false,true,false,false,0);
    }

    private static void directMouse() {
        var ship = new ShipPilot();
        for(int i=0;i<20;i++) {
            var frame = mouse(ship,i%2==0?.28:-.28);
            check(Math.abs(frame.yaw())<.04 && Math.abs(frame.pitch())<.04,"damp alternating mouse jitter");
        }
        for(int i=0;i<5;i++) mouse(ship,2.8);
        var turn = mouse(ship,2.8);
        check(turn.yaw()>.99 && turn.pitch()<-.99,"preserve sustained mouse authority");
        for(int i=0;i<3;i++) mouse(ship,0);
        check(Math.abs(mouse(ship,0).yaw())<.02,"mouse stops promptly");
        mouse(ship,2.8);
        ship.reset();
        check(mouse(ship,0).yaw()==0,"no mouse history after reset");
        scenarios++;
    }

    private static void shipTetherLook() {
        for (int sign : new int[]{-1, 1}) {
            var ship = new ShipPilot();
            var pull = ship.sample(false,0,0,0,0,0,0,0,0,sign*12,true,true,false,false,0);
            check(pull.pitch()*sign>0 && pull.pullY()*sign>0,"tether follows mouse Y");
            var look = ship.sample(false,0,0,0,0,0,0,1,10,10,true,true,false,true,0);
            check(look.pullY()==0 && look.pitch()==0 && look.yaw()==0 && look.roll()>0,"look clears tether and keeps roll");
        }
        scenarios++;
    }

    private static void shipSpeedFeel() {
        var ship = new ShipPilot();
        var slow = ship.sample(false, 0, 0, 0, 0, 1, 0, 0, 0, 0, true, true, false, false, 5);
        ship.reset();
        var fast = ship.sample(false, 0, 0, 0, 0, 1, 0, 0, 0, 0, true, true, false, false, 45);
        check(Math.abs(fast.roll()) > Math.abs(slow.roll()), "high-speed auto-bank is stronger");
        ship.reset();
        ship.sample(false, 0, 0, 0, 0, 0, 0, 0, 18, 0, true, false, false, false, 20);
        float tail = ship.sample(false, 0, 0, 0, 0, 0, 0, 0, 0, 0, true, false, false, false, 20).yaw();
        check(Math.abs(tail) < .5, "mouse release cuts steering tail");
        ship.reset();
        ship.sample(false, 0, 0, 0, 0, 1, 0, 0, 0, 0, true, false, false, false, 20);
        float reverse = ship.sample(false, 0, 0, 0, 0, -1, 0, 0, 0, 0, true, false, false, false, 20).yaw();
        check(reverse < 0, "opposite turn brakes and reverses promptly");
        scenarios++;
    }

    private static void shipAssists() {
        var ship = new ShipPilot();
        var onlyBank = ship.sample(false,0,0,0,0,1,0,0,0,0,true,true,false,false,false,45,45);
        check(onlyBank.roll()>0 && ship.fov()>0, "bank independent of level");
        var turn = ship.coordinate(onlyBank,35,0,2,1.6f);
        double a = Math.toRadians(35);
        check(Math.abs(turn.pitch()*1.6*Math.cos(a)+turn.yaw()*2*Math.sin(a)) < .0001,
                "coordinated yaw holds nose height");
        ship.reset();
        check(ship.fov()==0, "reset clears FOV");
        var level = ship.sample(false,30,0,0,0,0,0,0,0,0,true,false,true,false,false,45,45);
        check(level.roll()<0, "level independent of bank");
        ship.reset();
        for (int i=0;i<20;i++) {
            var brake = ship.sample(false,0,0,-1,0,0,0,0,0,0,true,false,false,false,false,
                    i<10 ? 1 : 8,i<10 ? 1 : 0);
            check(brake.drive()==0, "brake through forward and sideways drift");
        }
        for (int i=0;i<6;i++) {
            var reverse = ship.sample(false,0,0,-1,0,0,0,0,0,0,true,false,false,false,false,0,0);
            check(i<5 ? reverse.drive()==0 : reverse.drive()<0, "reverse after hover");
        }
        scenarios++;
    }

    private static void shipReversal() {
        for (int sign : new int[]{1,-1}) {
            var ship = new ShipPilot();
            float tap = shipRoll(ship, sign) * sign;
            check(tap > 0 && tap < .3 && shipRoll(ship,0) == 0, "short tap stops");
            for (int i=0;i<5;i++) shipRoll(ship,sign);
            float prev = 1;
            for (int i=0;i<4;i++) {
                float next = shipRoll(ship,-sign) * sign;
                check(next >= 0 && next < prev && prev-next <= .33f, "brake before reversing");
                prev = next;
            }
            check(prev == 0 && shipRoll(ship,-sign)*sign < 0,"cross zero on separate ticks");
            ship.reset();
            check(shipRoll(ship,0)==0,"no retained roll");
        }
        scenarios++;
    }

    private static void supportedProfiles() {
        check(FlightController.supports(PLANE) && FlightController.supports(HELI)
                && FlightController.supports(GYRO), "expected all three profiles");
        for (String profile : new String[] {"AIRSHIP", "QUADCOPTER", "GROUND", "SPACECRAFT", null})
            check(!FlightController.supports(caps(profile, true)), "unsupported " + profile);
        check(!FlightController.supports(null) && !FlightController.supports(caps("AIRPLANE", false)),
                "no session or old protocol");
        for (float rate : new float[] {0, -1, Float.NaN, Float.POSITIVE_INFINITY})
            check(!FlightController.supports(new FlightControlCapabilities("id", "AIRPLANE", true,
                    1, rate, 2, 75, 180, true)), "invalid rate");
        scenarios++;
    }

    private static void manualAndBounds() {
        var controller = new FlightController();
        var banked = attitude(2, 15, 68);
        var manual = sample(controller, banked, PLANE, new Input(-1, 1, -1, 0, false), false);
        check(manual.throttle() == -1 && manual.pitch() == 1 && manual.roll() == -1
                && manual.yaw() == 0 && manual.status().equals("MANUAL"), "manual axes");
        var released = sample(controller, banked, PLANE, IDLE, false);
        check(released.pitch() == 0 && released.roll() == 0, "no automatic attitude in manual");
        var invalid = controller.sample(banked, PLANE, null,
                new Input(Float.NaN, Float.POSITIVE_INFINITY, -2, Double.NaN, false),
                false, Double.NaN, 0, 1, Double.NaN);
        check(invalid.throttle() == 0 && invalid.pitch() == 0 && invalid.roll() == -1
                && invalid.yaw() == 0, "finite frames");
        scenarios++;
    }

    private static void keyPairs() {
        var positive = Input.keys(true, false, true, false, false, true, 0, false);
        check(positive.throttle() == 1 && positive.pitch() == 1 && positive.roll() == 1, "Space/W/D");
        var negative = Input.keys(false, true, false, true, true, false, 0, false);
        check(negative.throttle() == -1 && negative.pitch() == -1 && negative.roll() == -1, "Shift/S/A");
        var both = Input.keys(true, true, true, true, true, true, 0, false);
        for (var caps : new FlightControlCapabilities[] {PLANE, HELI, GYRO}) {
            var controller = new FlightController();
            if (caps != PLANE) capture(controller, caps);
            var frame = sample(controller, attitude(0, 8, -6), caps, both, true);
            check(frame.pitch() == 0 && frame.roll() == 0 && frame.throttle() == 0,
                    "paired keys cancel even during assistance");
        }
        scenarios++;
    }

    private static void headingAcrossNorth() {
        var controller = new FlightController();
        float yaw = 178, sent = 0, previous = 0;
        // Every second sample repeats even though the simulated aircraft keeps moving.
        for (int tick = 0; tick < 100; tick++) {
            if ((tick & 1) == 0) sent = yaw;
            var frame = sample(controller, attitude(sent, 0, 0), PLANE,
                    new Input(0, 0, 0, tick == 0 ? 100 : 0, false), false);
            if (tick < 4) check(frame.yaw() > 0, "shortest heading and continued tracking");
            check(Math.abs(frame.yaw() - previous) < 0.221 && Math.abs(frame.yaw()) <= 1,
                    "yaw rate and acceleration bounds");
            previous = frame.yaw();
            yaw = (float) FlightController.wrap(yaw + PLANE.yawRate() * frame.yaw());
        }
        double turn = FlightController.wrap(yaw - 178);
        check(turn > 5 && turn < 15 && Math.abs(previous) < 0.001,
                "crossed the seam, dropped residual heading and stopped");
        scenarios++;
    }

    private static void headingReversal() {
        var controller = new FlightController();
        float previous = 0;
        for (int tick = 0; tick < 15; tick++) {
            float output = sample(controller, attitude(0, 0, 0), PLANE,
                    new Input(0, 0, 0, tick == 0 ? 450 : tick == 5 ? -900 : 0, false), false).yaw();
            check(Math.abs(output - previous) <= 0.221, "smooth reversal");
            if (tick == 5) check(output > 0, "no step reversal");
            previous = output;
        }
        check(previous < -0.5, "reversed heading");
        scenarios++;
    }

    private static void delayedHeading() {
        for (double response : new double[]{0.05, 0.16, 0.30}) {
            for (double damping : new double[]{0.1, 0.45, 0.85}) {
                var controller = new FlightController();
                float[] yaw = new float[401];
                for (int tick = 0; tick < 400; tick++) {
                    // 10 Hz telemetry with five additional ticks of delay.
                    int delayed = Math.max(0, (tick & ~1) - 5);
                    var command = new Input(0, 0, 0, tick == 0 ? 600 : 0, false);
                    var f = controller.sample(attitude(yaw[delayed], 0, 0), PLANE, null, command,
                            false, 0.15, response, damping, 0);
                    yaw[tick + 1] = yaw[tick] + PLANE.yawRate() * f.yaw();
                    if (tick > 320) check(Math.abs(yaw[tick] - yaw[320]) < 0.1
                            && yaw[tick] > 10 && yaw[tick] < 90, "delayed yaw stability");
                }
            }
        }
        scenarios++;
    }

    private static void stoppedMouseDropsHeading() {
        for (boolean body : new boolean[]{false, true}) {
            var controller = new MouseAxisController();
            float last = 0;
            for (int tick = 0; tick < 150; tick++) {
                double delta = tick < 6 ? 400 : 0;
                last = body ? controller.sampleBody(2, delta, false, .15, .16, .45)
                        : controller.sample(0, 2, delta, false, .15, .16, .45);
                check(last >= 0 && last <= 1, "release never sends a reversal");
                if (tick == 5) check(last > 0.6, "accumulated motion steers the nose");
            }
            check(Math.abs(last) < .001, "no lingering turn even when the reported heading never changed");
        }
        scenarios++;
    }

    private static void mousePitch() {
        var controller = new FlightController();
        var body = new FlightControlCapabilities("id", "AIRPLANE", true, 2, 2, 3, 180, 180, true);
        var air = attitude(0, 98, 0);
        Frame moving = controller.sample(air, body, null, IDLE, -120, true, .15, .16, .45, 0);
        check(moving.pitch() < 0 && moving.roll() == 0 && moving.status().equals("MANUAL"),
                "upward mouse drives local pitch past vertical and pauses leveling");

        var keyboard = Input.keys(false, false, true, false, false, false, 0, false);
        Frame override = controller.sample(air, body, null, keyboard, -300, false, .15, .16, .45, 0);
        check(override.pitch() == 1 && sample(controller, air, body, IDLE, false).pitch() == 0,
                "idle mouse cannot replay a gesture after explicit pitch input");

        var parked = motion(0, 64, 0, 0, 0, 0, 0, true, 10, 20);
        check(controller.sample(parked, body, null, IDLE, 120, false, .15, .16, .45, 0).pitch() == 0
                        && sample(controller, air, body, IDLE, false).pitch() == 0,
                "mouse pitch cannot trigger taxi or carry over on takeoff");
        for (var caps : new FlightControlCapabilities[]{HELI, GYRO}) {
            Frame rotor = controller.sample(air, caps, null, IDLE, 120, false, .15, .16, .45, 0);
            check(rotor.pitch() > 0, "downward mouse controls " + caps.flightProfile());
            var observing = new Input(0, 0, 0, 0, true);
            check(controller.sample(air, caps, null, observing, -120, false, .15, .16, .45, 0).pitch() == 0
                            && sample(controller, air, caps, IDLE, false).pitch() == 0,
                    "free look discards mouse pitch");
        }
        scenarios++;
    }

    private static void resetAndFreeLook() {
        var controller = new FlightController();
        var mouse = new Input(0, 0, 0, 300, false);
        sample(controller, attitude(0, 0, 0), PLANE, mouse, true);
        var free = sample(controller, attitude(25, 0, 0), PLANE, new Input(0, 0, 0, 900, true), true);
        check(free.yaw() == 0 && sample(controller, attitude(90, 0, 0), PLANE, IDLE, true).yaw() == 0,
                "free look and re-anchor");
        sample(controller, attitude(90, 0, 0), PLANE, mouse, true);
        controller.reset();
        check(sample(controller, attitude(-30, 0, 0), PLANE, IDLE, true).yaw() == 0,
                "new session forgot heading");
        sample(controller, attitude(90, 0, 0), PLANE, mouse, true);
        check(sample(controller, attitude(-40, 0, 0), HELI, IDLE, true).yaw() == 0,
                "profile change forgot heading");
        scenarios++;
    }

    private static void trimAndInversion() {
        var controller = new FlightController();
        var oneAxis = sample(controller, attitude(0, 35, 95), PLANE, new Input(1, 1, 0, 0, false), true);
        check(oneAxis.throttle() == 1 && oneAxis.pitch() == 1 && oneAxis.roll() > 0,
                "pitch override, independent roll");
        var otherAxis = sample(controller, attitude(0, 35, 95), PLANE, new Input(-1, 0, 1, 0, false), true);
        check(otherAxis.throttle() == -1 && otherAxis.pitch() < 0 && otherAxis.roll() == 1,
                "roll override, independent pitch");
        float a = sample(controller, attitude(0, 0, 179.9f), PLANE, IDLE, true).roll();
        float b = sample(controller, attitude(0, 0, -179.9f), PLANE, IDLE, true).roll();
        check(a > 0 && b < 0, "approach inverted from either side");
        float pitch = 35, roll = 179;
        // Allow the intentionally slower recovery to converge from an inverted airframe.
        for (int i = 0; i < 160; i++) {
            var frame = controller.sample(attitude(0, pitch, roll), PLANE, null, IDLE,
                    true, 0.15, 0.16, 0.45, -3);
            pitch += PLANE.pitchRate() * frame.pitch();
            roll += PLANE.rollRate() * frame.roll();
            check(frame.throttle() == 0 && frame.yaw() == 0, "level must preserve throttle and heading");
        }
        check(Math.abs(pitch - 12) < 0.06 && Math.abs(roll - 180) < 0.06, "recovery stops at trimmed band edge");
        scenarios++;
    }

    private static void planePitchBand() {
        var body = new FlightControlCapabilities("id", "AIRPLANE", true, 5, 4, 4.5f, 180, 180, true);
        var controller = new FlightController();
        for (var caps : new FlightControlCapabilities[] {PLANE, body}) {
            for (int sign : new int[] {-1, 1}) {
                var outside = sample(controller, attitude(0, sign * 16, 0), caps, IDLE, true);
                check(Math.abs(outside.pitch() * caps.pitchRate() + sign * .085) < .001,
                        "correct only excess pitch");
                for (int angle : new int[] {15, 8}) {
                    var frame = sample(controller, attitude(0, sign * angle, 45), caps, IDLE, true);
                    check(frame.pitch() == 0 && frame.roll() < 0, "level wings without pitch input");
                }
                check(controller.sample(attitude(0, sign * 20, 0), caps, null, IDLE,
                        true, .15, .16, .45, sign * 5).pitch() == 0, "band follows trim");
            }
        }
        for (var caps : new FlightControlCapabilities[] {PLANE, body}) {
            for (int sign : new int[] {-1, 1}) {
                controller.reset();
                for (int angle : new int[] {80, 92, 96, 88, 84}) {
                    var frame = sample(controller, attitude(0, 10, sign * angle), caps, IDLE, true);
                    boolean inverted = angle == 96 || angle == 88;
                    check(frame.pitch() == 0 && (inverted ? 1 : -1) * frame.roll() * sign > 0,
                            "knife-edge hysteresis at " + angle);
                }
                var stable = sample(controller, attitude(0, -12, sign * 180), caps, IDLE, true);
                check(stable.pitch() == 0 && stable.roll() == 0, "steady inverted");
            }
        }
        check(sample(controller, attitude(0, 25, 180), body, IDLE, true).pitch() > 0,
                "inverted body pitch corrects toward the band");
        check(sample(controller, attitude(0, 170, 0), body, IDLE, true).roll() == 0,
                "inverted after half loop");
        var folded = sample(controller, attitude(0, 170, 150), body, IDLE, true);
        check(folded.pitch() == 0 && folded.roll() > 0, "normalize before applying pitch band");
        check(FlightController.levelBody(attitude(0, 8, 0), body, 0, 0, 0).pitch() < 0,
                "exact leveling remains available for landing");
        scenarios++;
    }

    private static void fixedWingInertia() {
        var caps = new FlightControlCapabilities("id", "AIRPLANE", true, 2, 2, 3, 180, 180, true);
        for (int sign : new int[]{-1, 1}) for (int up : new int[]{-1, 1}) {
            var controller = new FlightController(() -> true);
            float pitch = sign * 28, rate = 0;
            float bank = up < 0 ? 180 : 0;
            // A delayed control stream with residual angular velocity on release.
            float[] commands = new float[4];
            for (int t = 0; t < 95; t++) {
                int slot = t % commands.length;
                float applied = commands[slot];
                var frame = sample(controller, attitude(0, pitch, bank), caps, IDLE, true);
                commands[slot] = frame.pitch();
                if (applied == 0) rate *= .85f;
                else rate += (applied * caps.pitchRate() - rate) * .35f;
                pitch += up * rate;
                check(sign * pitch > 14, "aero recovery overshot the band " + pitch);
            }
            check(Math.abs(pitch - 15 * sign) < .5, "aero recovery near band edge " + pitch);
            var inside = attitude(0, 7 * sign, bank);
            check(sample(controller, inside, caps, IDLE, true).pitch() == 0, "hold pitch within band");
            var manual = new Input(1, -1, .5f, 0, false);
            var frame = sample(controller, inside, caps, manual, true);
            check(frame.pitch() == -1 && frame.roll() == .5f && frame.throttle() == 1, "full manual authority");
        }
        scenarios++;
    }

    private static void gradualRecovery() {
        for (var caps : new FlightControlCapabilities[] {PLANE,
                new FlightControlCapabilities("id", "HELICOPTER", true, 2, 2, 3, 180, 180, true)}) {
            var controller = new FlightController();
            var banked = attitude(0, 0, 75);
            check(sample(controller, banked, caps, new Input(0, 0, 1, 0, false), true).roll() == 1,
                    "manual bank remains full rate");
            float first = sample(controller, banked, caps, IDLE, true).roll();
            float second = sample(controller, banked, caps, IDLE, true).roll();
            check(Math.abs(first + .09f) < 1e-6 && Math.abs(second + .18f) < 1e-6,
                    "assistance ramps in after release");
        }
        scenarios++;
    }

    private static void rotorSafety() {
        for (var caps : new FlightControlCapabilities[] {HELI, GYRO}) {
            var controller = new FlightController();
            for (int i = 0; i < 100; i++) {
                var grounded = sample(controller, motion(0, 64, 0, 0, 0, 0, 0, true, 10, 20), caps, IDLE, true);
                check(grounded.status().equals("GROUND") && grounded.throttle() == 0, "no auto-launch");
            }
            var launch = sample(controller, motion(0, 64, 0, 0, 0, 0, 0, true, 10, 20), caps,
                    new Input(1, 0, 0, 0, false), true);
            check(launch.throttle() == 1, "manual spin-up");
            var waiting = sample(controller, motion(0, 75, 0, 0, 0, 0, 0, false, 0, 0), caps, IDLE, true);
            var empty = sample(controller, motion(0, 75, 0, 0, 0, 0, 0, false, 0, 20), caps, IDLE, true);
            check(waiting.status().equals("WAIT_HUD") && empty.status().equals("NO_POWER"), "HUD distinction");
            for (int i = 0; i < 50; i++) {
                var falling = sample(controller, motion(0, 75, 0, 0, -0.2, 0, 0, false, 10, 20), caps, IDLE, true);
                check(falling.status().equals("SPINUP") && falling.throttle() == 0, "no forced hover");
            }
            if (caps == GYRO) {
                for (int i = 0; i < 64; i++) {
                    sample(controller, motion(0, 75, 0, 0, 0.3, 0, 0, i < 20, 10, 20), caps,
                            new Input(1, 0, 0, 0, false), true);
                }
                for (int i = 0; i < 30; i++) {
                    var early = sample(controller, motion(0, 78, 0, 0, 0.3, 0, 0, false, 10, 20), caps, IDLE, true);
                    check(early.status().equals("SPINUP") && early.throttle() == 0, "incomplete pre-spin");
                }
            }
            var missing = controller.sample(attitude(0, 5, -5), caps, null, IDLE, true, 0.15, 0.16, 0.45, 0);
            check(missing.status().equals("STABILIZE") && missing.throttle() == 0, "missing pack data");
        }
        scenarios++;
    }

    private static void hoverHeadingAndRecapture() {
        for (var caps : new FlightControlCapabilities[] {HELI, GYRO}) {
            var controller = new FlightController();
            capture(controller, caps);
            var drift = motion(1, 81, 1, 0.1, 0.1, 0.1, 0, false, 10, 20);
            var correction = sample(controller, drift, caps, IDLE, true);
            check(correction.throttle() < 0 && correction.roll() > 0 && correction.pitch() < 0, "drift control");
            var turned = motion(1, 81, 1, 0.1, 0.1, 0.1, 90, false, 10, 20);
            correction = sample(controller, turned, caps, IDLE, true);
            check(correction.pitch() > 0 && correction.roll() > 0, "heading transform");
            var repositioned = motion(12, 74, -3, 0, 0, 0, 90, false, 10, 20);
            var manual = sample(controller, repositioned, caps, new Input(-1, -1, 1, 0, false), true);
            check(manual.throttle() == -1 && manual.pitch() == -1 && manual.roll() == 1, "manual takeover");
            var newTarget = sample(controller, repositioned, caps, IDLE, true);
            check(newTarget.throttle() == 0 && newTarget.pitch() == 0 && newTarget.roll() == 0,
                    "recapture instead of returning to old position");
        }
        scenarios++;
    }

    private static void lostAuthority() {
        var controller = new FlightController();
        capture(controller, HELI);
        var displaced = motion(2, 80, 0, 0, 0, 0, 0, false, 10, 20);
        for (int tick = 0; tick < 160; tick++) sample(controller, displaced, HELI, IDLE, true);
        var limited = sample(controller, displaced, HELI, IDLE, true);
        check(limited.status().equals("LIMIT") && limited.throttle() == 0 && limited.roll() == 0,
                "no lateral authority");
        var stick = sample(controller, displaced, HELI, new Input(0, 0, 1, 0, false), true);
        check(stick.roll() == 1, "manual access after degraded assistance");
        scenarios++;
    }

    private static void capture(FlightController controller, FlightControlCapabilities caps) {
        for (int i = 0; i < 40; i++) sample(controller, attitude(0, 0, 0), caps, IDLE, true);
        check(sample(controller, attitude(0, 0, 0), caps, IDLE, true).status().equals("HOVER"), "steady hover");
    }

    private static FlightControlCapabilities caps(String profile, boolean independent) {
        boolean plane = "AIRPLANE".equals(profile);
        return new FlightControlCapabilities("id", profile, independent, 5, 4, 4.5f,
                plane ? 75 : 48, plane ? 180 : 48, plane);
    }

    private static FlightSimContext attitude(float yaw, float pitch, float roll) {
        return new FlightSimContext("demo", "id", 0, 80, 0, 0, 0, 0, yaw, pitch, roll, 10, 20, 20, 20,
                false, 0, false);
    }

    private static FlightSimContext motion(double x, double y, double z, double vx, double vy, double vz,
                                           float yaw, boolean ground, float fuel, float maxFuel) {
        return new FlightSimContext("demo", "id", x, y, z, vx, vy, vz, yaw, 0, 0, fuel, maxFuel, 20, 20,
                ground, 0, false);
    }

    private static Frame sample(FlightController controller, FlightSimContext ctx,
                                FlightControlCapabilities caps, Input in, boolean assist) {
        var params = new VehicleFlightParams("id", "demo", caps.flightProfile(), 0.04f, 5, 4, 0,
                0, 45, 1, 64, 16);
        return controller.sample(ctx, caps, params, in, assist, 0.15, 0.16, 0.45, 0);
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError(reason);
    }
}

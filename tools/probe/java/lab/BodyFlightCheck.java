package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.integration.FlyMeCapabilities;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class BodyFlightCheck {
    private static double turn, previous, minY, maxY, startZ, maxZ, returnTravel, minUp = 1;
    private static Vec3 bankRight, bankForward;
    private static double originalViewY, totalHeading, previousHeading, lateHeading;
    private static double originalViewX, originalViewZ;
    private static float originalPitch;
    private static VehicleAttitude lateralStart, lateralRight;
    private static double lateralSettledX;
    private static double helicopterRoll, previousRoll, helicopterPitch, helicopterCameraUp = 1;
    private static double recoveryStart, recoveryStep;

    private static VehicleAttitude pose() {
        return FlyMeApi.currentVehicleAttitude().filter(VehicleAttitude::localPlayerPiloting).orElseThrow();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("[LAB] " + message);
    }

    private static void setup(Minecraft client, String vehicle) {
        AerobaticsClient.settings().enabled = true;
        AerobaticsClient.settings().assist = false;
        AerobaticsClient.changed();
        client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        client.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:" + vehicle);
    }

    private static double wrapped(double a) {
        return a - 360 * Math.floor((a + 180) / 360);
    }

    private static Vec3 forward(VehicleAttitude a) {
        double yaw = Math.toRadians(a.yaw()), pitch = Math.toRadians(a.pitch());
        return new Vec3(-Math.sin(yaw)*Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw)*Math.cos(pitch));
    }

    private static Vec3 right(VehicleAttitude a) {
        double y = Math.toRadians(a.yaw()), p = Math.toRadians(a.pitch()), r = Math.toRadians(a.roll());
        return new Vec3(Math.cos(y)*Math.cos(r)-Math.sin(y)*Math.sin(p)*Math.sin(r),
                Math.cos(p)*Math.sin(r), Math.sin(y)*Math.cos(r)+Math.cos(y)*Math.sin(p)*Math.sin(r));
    }

    // The aerodynamic solver needs forward airspeed. A stationary mid-air
    // spawn is already in a stall before we can take the pilot seat.
    private static int climb(Minecraft client, int t, int altitude, int extraTicks) {
        boolean runway = FlyMeCapabilities.aeroAvailable();
        if (t == 0) client.player.connection.sendCommand("tp @s 0 " + (runway ? -60 : altitude) + " 0 0 0");
        if (t == 10) setup(client, "airplane");
        if (!runway) return t;
        var keys = AerobaticsClient.bindings();
        keys[4].setDown(t >= 24);
        keys[1].setDown(t >= 85 && t < 96);
        if (t == extraTicks + 125) {
            check(!pose().onGround() && pose().y() > -20 && 20 * pose().velocityZ() > 8,
                    "airborne climb y=" + pose().y() + " speedZ=" + 20*pose().velocityZ());
        }
        return t - extraTicks;
    }

    static boolean airplane(Minecraft client, int t) {
        t = climb(client, t, 90, 230);
        if (t < 24) return false;
        var keys = AerobaticsClient.bindings();
        if (t == 45) check(FlyMeApi.currentControlCapabilities().orElseThrow().pitchLimit() >= 180,
                "both sides negotiated continuous body pitch");
        keys[4].setDown(t >= 23 && t < 155);
        keys[3].setDown(t >= 354 && t < 374);
        keys[1].setDown(t >= 386 && t < 403);
        if (t >= 155 && t < 326) Probe.mouse(0, 120);
        if (t >= 155 && t < 350) {
            VehicleAttitude a = pose();
            Vec3 f = forward(a);
            double angle = Math.toDegrees(Math.atan2(-f.y(), f.z()));
            if (t == 155) {
                minY = maxY = a.y();
                startZ = maxZ = a.z();
            } else {
                turn += wrapped(angle - previous);
                maxY = Math.max(maxY, a.y());
                minY = Math.min(minY, a.y());
                maxZ = Math.max(maxZ, a.z());
                // Measure the backward leg while inverted. By the end of the
                // loop a fast aircraft can already be past the first apex.
                if (maxZ - startZ > 5 && f.z() < 0)
                    returnTravel = Math.max(returnTravel, maxZ - a.z());
            }
            previous = angle;
            if (t % 20 == 0) System.out.println("[LAB] loop " + t + " " + turn + " y=" + a.y() + " z=" + a.z());
            minUp = Math.min(minUp, client.gameRenderer.mainCamera().upVector().y());
            if (t == 245) Probe.shot(client);
            if (t == 349) {
                check(turn < -350 && turn > -380 && !a.onGround()
                                && maxY - minY > 10 && returnTravel > 5 && maxZ - startZ > 5,
                        "mouse completes an airborne loop, turn=" + turn + " altitudeSpan=" + (maxY-minY)
                                + " forwardExcursion=" + (maxZ-startZ) + " returnTravel=" + returnTravel);
                check(minUp < -.8, "third-person camera passes through inverted up=" + minUp);
            }
        }
        if (t == 385) {
            bankRight = right(pose());
            bankForward = forward(pose());
        }
        if (t == 415) {
            Vec3 turnAxis = right(pose());
            Vec3 nose = forward(pose());
            check(bankRight.dot(turnAxis) > .995 && bankForward.dot(nose) < .95
                            && Math.abs(nose.x() - bankForward.x()) > .1,
                    "banked pitch rotates about wing axis dot=" + bankRight.dot(turnAxis));
            return true;
        }
        return false;
    }

    static boolean rotor(Minecraft client, int t) {
        if (t == 0) setup(client, "helicopter");
        AerobaticsClient.bindings()[4].setDown(t >= 20 && t < 90);
        var freeLook = KeyMapping.get("key.flymetothemcoo.free_look");
        if (t == 98) {
            check(AerobaticsClient.fixedPitchCamera() && !pose().onGround(),
                    "helicopter is airborne with the camera aligned to the airframe");
            originalViewY = client.gameRenderer.mainCamera().forwardVector().y();
            originalPitch = pose().pitch();
            Probe.mouse(0, 240);
        }
        if (t == 126) {
            double dy = client.gameRenderer.mainCamera().forwardVector().y() - originalViewY;
            check(dy < -.05 && pose().pitch() - originalPitch > 4,
                    "vertical mouse lowers the airframe and F5 view together, delta=" + dy);
            checkPitch(client, 1, "F5 view matches the helicopter body");
            originalPitch = pose().pitch();
            var view = client.gameRenderer.mainCamera().forwardVector();
            originalViewX = view.x();
            originalViewZ = view.z();
            freeLook.setDown(true);
            Probe.mouse(140, 240);
        }
        if (t == 134) {
            checkPitch(client, 1, "helicopter Alt free look holds airframe pitch");
            check(Math.abs(pose().pitch() - originalPitch) < 1.5, "Alt prevents mouse pitch commands");
            var view = client.gameRenderer.mainCamera().forwardVector();
            check(Math.hypot(view.x() - originalViewX, view.z() - originalViewZ) > .05,
                    "helicopter Alt free look still moves horizontally");
            freeLook.setDown(false);
        }
        if (t == 138) {
            previousHeading = pose().yaw();
        }
        if (t == 140 || t == 146 || t == 151) Probe.mouse(2400, 0);
        if (t > 138 && t <= 258) {
            double yaw = pose().yaw(), step = wrapped(yaw - previousHeading);
            if (step < -.3) throw new AssertionError("unexpected reverse yaw " + step);
            totalHeading += step;
            previousHeading = yaw;
        }
        if (t == 220) lateHeading = totalHeading;
        if (t == 258) {
            check(totalHeading > 20 && totalHeading < 110 && Math.abs(totalHeading-lateHeading) < 1,
                    "fast horizontal input relaxes and stops rightward, total=" + totalHeading
                            + " late drift=" + (totalHeading-lateHeading));
            return true;
        }
        return false;
    }

    static boolean droplet(Minecraft client, int t) {
        var freeLook = KeyMapping.get("key.flymetothemcoo.free_look");
        if (t == 0) {
            setup(client, "droplet");
            AerobaticsClient.settings().enabled = false;
            AerobaticsClient.settings().assist = true;
            AerobaticsClient.changed();
        }
        if (t == 65) {
            check(pose().onGround() && AerobaticsClient.flying(),
                    "droplet defaults to aerobatics even with the general switch off");
            var caps = FlyMeApi.currentControlCapabilities().orElseThrow();
            check(caps.flightProfile().equals("SPACESHIP") && caps.pitchLimit() == 180,
                    "server negotiates the native spaceship axes");
            minY = pose().y();
        }
        var shipKeys = AerobaticsClient.shipBindings();
        shipKeys[4].setDown(t >= 66 && t < 111);
        shipKeys[5].setDown(t >= 426 && t < 605);
        shipKeys[7].setDown(t >= 343 && t < 372);
        shipKeys[8].setDown(t >= 390 && t < 419);
        if (t == 121) {
            maxY = pose().y();
            check(!pose().onGround() && maxY > minY + 3, "Space lifts the droplet, height=" + (maxY-minY));
        }
        if (t == 281) {
            maxY = pose().y();
            freeLook.setDown(true);
            Probe.mouse(330, 0);
        }
        if (t == 294) {
            Probe.shot(client);
            freeLook.setDown(false);
        }
        if (t >= 299 && t < 314) Probe.mouse(0, 100);
        if (t == 330) check(!pose().onGround() && Math.abs(pose().y() - maxY) < .5,
                "droplet holds altitude after Space is released, drift=" + (pose().y() - maxY));
        if (t == 330) check(pose().pitch() < -10, "spaceship mouse pitch changes the airframe independently of thrust");
        if (t == 342) lateralStart = pose();
        if (t == 377) {
            check(strafeDisplacement(lateralStart, pose()) < -5, "Z strafes left during aerobatics");
            lateralStart = pose();
        }
        if (t == 424) check(strafeDisplacement(lateralStart, pose()) > 5, "C strafes right during aerobatics");
        if (t == 606) {
            check(pose().onGround() && Math.abs(pose().y() - minY) < .5,
                    "left Shift brings the droplet back to the surface, y=" + pose().y());
            AerobaticsClient.setEnabled(false);
            AerobaticsClient.changed();
        }
        if (t == 615) {
            check(!AerobaticsClient.flying(), "watercraft mode switch releases aerobatics");
            return true;
        }
        return false;
    }

    static boolean dropletSpeed(Minecraft client, int elapsed) throws ReflectiveOperationException {
        if (elapsed == 0) {
            AerobaticsClient.settings().enabled = false;
            AerobaticsClient.settings().setEnabledFor("SPACESHIP", false);
            AerobaticsClient.changed();
            client.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:droplet");
        }
        // Allow the fresh proxy to acquire its seat before the ordinary flight sequence.
        int t = elapsed + 460;
        KeyMapping.get("key.flymetothemcoo.throttle_up").setDown(t >= 520 && t < 573);
        KeyMapping.get("key.flymetothemcoo.steer_left").setDown(t >= 615 && t < 636);
        KeyMapping.get("key.flymetothemcoo.steer_right").setDown(t >= 656 && t < 677);
        KeyMapping.get("key.flymetothemcoo.pitch_down").setDown(t >= 704 && t < 800 || t >= 1040 && t < 1140);
        KeyMapping.get("key.flymetothemcoo.pitch_up").setDown(t >= 890 && t < 951 || t >= 978 && t < 1025);
        KeyMapping.get("key.flymetothemcoo.strafe_left").setDown(t >= 1200 && t < 1239);
        KeyMapping.get("key.flymetothemcoo.strafe_right").setDown(t >= 1265 && t < 1304);
        if (t == 614) {
            check(!AerobaticsClient.flying() && !pose().onGround(), "ordinary Fly controls are active after disabling aerobatics");
            lateralStart = pose();
        }
        if (t == 633) check(pose().roll() < -6 && pose().roll() >= -12.1, "ordinary bank follows A");
        if (t == 655) {
            var a = pose();
            check(wrapped(a.yaw() - lateralStart.yaw()) < -12
                            && Math.hypot(a.x() - lateralStart.x(), a.z() - lateralStart.z()) < 1
                            && Math.abs(a.roll()) < .3,
                    "A yaws left without lateral drive and levels on release, roll="+a.roll());
            lateralStart = a;
        }
        if (t == 699) {
            var a = pose();
            check(wrapped(a.yaw() - lateralStart.yaw()) > 12
                            && Math.hypot(a.x() - lateralStart.x(), a.z() - lateralStart.z()) < 1,
                    "D yaws right without lateral drive");
            lateralStart = a;
        }
        if (t == 725) {
            double speed = forwardSpeed(pose());
            check(speed > 26, "W accelerates promptly, speed after one second=" + speed);
        }
        if (t == 797) checkSpeed(45, 0.6, "ordinary cruise in m/s");
        if (t == 829) {
            double speed = forwardSpeed(pose());
            check(speed >= -0.6 && speed < 12, "releasing W brakes promptly, speed after 1.45 seconds=" + speed);
        }
        if (t == 889) checkSpeed(0, .9, "automatic braking settles near zero");
        if (t == 949) checkSpeed(-10, 0.35, "ordinary reverse in m/s");
        if (t == 962) {
            var toggle = Class.forName("dev.flymetothemcoo.core.VehicleToggle");
            var garage = Class.forName("dev.flymetothemcoo.adapter262.client.net.ClientGuiState");
            garage.getMethod("setToggle", String.class, toggle, boolean.class)
                    .invoke(null, pose().instanceId(), toggle.getField("AFTERBURNER").get(null), true);
        }
        if (t == 1024) {
            check(FlyMeApi.currentVehicleStatus().orElseThrow().afterburner(), "the server reports afterburner active");
            checkSpeed(-10, 0.35, "boosted reverse in m/s");
        }
        if (t == 1139) checkSpeed(55, .6, "boosted cruise in m/s");
        if (t == 1199) {
            lateralStart = pose();
            var flight = KeyMapping.get("key.flymetothemcoo.strafe_left");
            var drop = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
                    .getBoundKeyOf(client.options.keyDrop);
            flight.setKey(drop);
            KeyMapping.resetMapping();
            KeyPriorityCheck.checkRoute(drop, flight, client.options.keyDrop);
            flight.setKey(flight.getDefaultKey());
            KeyMapping.resetMapping();
        }
        if (t == 1257) {
            check(strafeDisplacement(lateralStart, pose()) < -10, "Z strafes left in ordinary Fly");
            lateralStart = pose();
        }
        if (t == 1320) {
            check(strafeDisplacement(lateralStart, pose()) > 10, "C strafes right in ordinary Fly");
            return true;
        }
        return false;
    }

    private static double strafeDisplacement(VehicleAttitude seed, VehicleAttitude after) {
        double yaw = Math.toRadians(seed.yaw());
        return -(after.x() - seed.x()) * Math.cos(yaw) - (after.z() - seed.z()) * Math.sin(yaw);
    }

    private static double forwardSpeed(VehicleAttitude a) {
        double yaw = Math.toRadians(a.yaw());
        return 20 * (-a.velocityX() * Math.sin(yaw) + a.velocityZ() * Math.cos(yaw));
    }

    private static void checkSpeed(double target, double tolerance, String detail) {
        double speed = forwardSpeed(pose());
        check(Math.abs(speed - target) < tolerance, detail + "=" + speed);
    }

    static boolean helicopterAxes(Minecraft client, int t) {
        var keys = AerobaticsClient.bindings();
        if (t == 0) client.player.connection.sendCommand("tp @s 0 100 0 0 0");
        if (t == 10) setup(client, "helicopter_nostrafe");
        keys[4].setDown(t >= 22 && t < 130);
        keys[AerobaticsClient.STRAFE_RIGHT].setDown(t >= 145 && t < 182);
        keys[AerobaticsClient.STRAFE_LEFT].setDown(t >= 197 && t < 225);
        keys[1].setDown(t >= 232 && t < 302);
        keys[0].setDown(t >= 318 && t < 388);
        keys[3].setDown(t >= 405 && t < 532);
        if (t == 135) {
            var caps = FlyMeApi.currentControlCapabilities().orElseThrow();
            check(caps.pitchLimit() == 180 && caps.continuousRoll() && !pose().onGround(),
                    "helicopter continuous axes negotiated and airborne");
        }
        if (t == 145) lateralStart = pose();
        if (t == 182) {
            lateralRight = pose();
            check(lateralRight.x() < lateralStart.x() - 6 && Math.abs(lateralRight.z() - lateralStart.z()) < 1
                            && Math.abs(lateralRight.yaw() - lateralStart.yaw()) < .3
                            && Math.abs(lateralRight.roll() - lateralStart.roll()) < .3,
                    "right strafe with zero pack strafe, no bank/yaw, dx=" + (lateralRight.x() - lateralStart.x()));
        }
        if (t == 192) lateralSettledX = pose().x();
        if (t == 196) {
            var a = pose();
            check(Math.abs(a.x() - lateralSettledX) < .12 && Math.abs(a.x() - lateralRight.x()) < 2.5,
                    "right strafe settles after release, coast=" + (a.x() - lateralRight.x()));
        }
        if (t == 229) {
            var a = pose();
            check(a.x() > lateralRight.x() + 4 && Math.abs(a.roll() - lateralStart.roll()) < .3,
                    "left strafe reverses world travel without bank, dx=" + (a.x() - lateralRight.x()));
        }
        if (t >= 232 && t <= 314) helicopterPitch = Math.min(helicopterPitch, pose().pitch());
        if (t == 314) {
            check(helicopterPitch < -100 && !pose().onGround(),
                    "helicopter pitch crosses vertical, min=" + helicopterPitch);
            checkPitch(client, 1, "F5 camera follows helicopter pitch through vertical");
        }
        if (t == 404) {
            check(Math.abs(pose().pitch()) < 8, "opposite pitch brings the helicopter upright again");
            previousRoll = pose().roll();
        }
        if (t >= 405 && t <= 543) {
            double roll = pose().roll();
            helicopterRoll += wrapped(roll - previousRoll);
            previousRoll = roll;
            helicopterCameraUp = Math.min(helicopterCameraUp, client.gameRenderer.mainCamera().upVector().y());
        }
        if (t == 468) Probe.shot(client);
        if (t == 543) {
            check(helicopterRoll > 350 && !pose().onGround(), "helicopter completes roll, total=" + helicopterRoll);
            check(helicopterCameraUp < -.95, "third-person camera rolls with helicopter, up=" + helicopterCameraUp);
            return true;
        }
        return false;
    }

    private static int halfRollReleased, halfRolls;

    static boolean planeFeel(Minecraft client, int t, boolean cruiser) {
        var keys = AerobaticsClient.bindings();
        var freeLook = KeyMapping.get("key.flymetothemcoo.free_look");
        boolean runway = FlyMeCapabilities.aeroAvailable();
        if (t == 0) client.player.connection.sendCommand(runway ? "tp @s 0 -60 0 0 0" : "tp @s 0 115 0 0 0");
        if (t == 10) {
            setup(client, "airplane");
            AerobaticsClient.settings().enabled = false;
            AerobaticsClient.changed();
            client.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 31) {
            client.player.setXRot(42);
            client.player.xRotO = 42;
        }
        if (t == 35) {
            check(client.gameRenderer.mainCamera().forwardVector().y() < -.55,
                    "fixed-wing initial head pitch deliberately points down");
            AerobaticsClient.settings().enabled = true;
            AerobaticsClient.changed();
        }
        keys[4].setDown(t >= 36 && t < 138);
        keys[1].setDown(t >= 96 && t < (runway ? 106 : 111));
        if (Boolean.getBoolean("lab.timing") && t >= 50 && (t % 20 == 0 || t == 123)) {
            var a = pose();
            System.out.println("[LAB] plane input t=" + t + " up=" + keys[1].isDown()
                    + " pitch=" + a.pitch() + " y=" + a.y() + " speedZ=" + 20*a.velocityZ()
                    + " roll=" + a.roll() + " flying=" + AerobaticsClient.flying() + " ground=" + a.onGround());
            if (runway) try {
                System.out.println("[LAB] "+FlyMeApi.class.getMethod("currentAeroStatus").invoke(null));
            } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        }
        if (t == 50) {
            check(Math.abs(client.gameRenderer.mainCamera().xRot()) < .2
                    && Math.abs(client.player.getXRot() - 42) < .2,
                    "fixed-wing camera resets to neutral without changing stored head angle");
        }
        if (t == 55) {
            client.options.invertMouseY().set(true);
            freeLook.setDown(true);
            Probe.mouse(0, 200);
        }
        if (t == 61) {
            checkLook(client, 1, 0, -30, "inverted mouse cockpit Alt");
            freeLook.setDown(false);
            client.options.invertMouseY().set(false);
        }
        if (t == 67) checkPitch(client, 1, "cockpit recenters after Alt");
        if (t == 123) {
            check(pose().pitch() < -15 && !pose().onGround(), "aircraft pitched up with S, pitch="+pose().pitch());
            checkPitch(client, 1, "cockpit follows airframe pitch");
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        if (t == 133) checkPitch(client, 1, "F5 rear follows airframe pitch");
        if (t == 137) {
            originalPitch = pose().pitch();
            freeLook.setDown(true);
            Probe.mouse(120, 280);
        }
        if (t == 144) {
            checkLook(client, 1, 18, 42, "F5 rear Alt down and right");
            client.options.setCameraType(CameraType.FIRST_PERSON);
            Probe.mouse(0, -480);
        }
        if (t == 149) {
            checkLook(client, 1, 18, -30, "cockpit Alt up");
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (t == 153) {
            checkLook(client, -1, 18, -30, "F5 front Alt mirrored");
            check(Math.abs(pose().pitch()-originalPitch)<1.5, "Alt does not pitch aircraft");
            check(Math.abs(client.player.getXRot()-42)<.2, "Alt preserves player head pitch");
            freeLook.setDown(false);
        }
        if (t == 156) checkPitch(client, -1, "F5 front mirrors airframe pitch");
        if (t == 160) {
            recoveryStart = Math.abs(pose().pitch());
            AerobaticsClient.settings().assist = true;
            AerobaticsClient.changed();
        }
        if (t == 165) {
            recoveryStep = recoveryStart - Math.abs(pose().pitch());
            check(recoveryStep >= 0 && recoveryStep < 5, "first five recovery ticks move " + recoveryStep);
        }
        if (t == 251) {
            check(Math.abs(pose().pitch() + 15) < 1, "recovery stops at pitch boundary " + pose().pitch());
        }
        keys[0].setDown(t >= 252 && t < 255);
        int release = runway ? 279 : 275;
        keys[3].setDown(t >= 264 && t < release);
        if (t == release - 1) {
            originalPitch = pose().pitch();
            check(Math.abs(originalPitch) > 2 && Math.abs(originalPitch) < 14 && Math.abs(pose().roll()) > 10,
                    "bank inside pitch band " + originalPitch + " / " + pose().roll());
        }
        if (t == 360) {
            check(Math.abs(pose().roll()) < 1 && Math.abs(pose().pitch() - originalPitch) < 1,
                    "wings level with pitch retained " + pose().pitch() + " / " + pose().roll());
            if (cruiser) return true;
        }
        if (t > 360) {
            boolean invert = halfRolls == 0;
            double bank = Math.abs(pose().roll());
            double remaining = invert ? 180 - bank : bank;
            if (halfRollReleased == 0) {
                keys[3].setDown(remaining > 45);
                if (remaining <= 45) halfRollReleased = t;
            } else if (t - halfRollReleased >= 95) {
                check(remaining < 1 && Math.abs(pose().pitch() - originalPitch) < 1,
                        "half roll " + (invert ? "inverted" : "upright") + " pitch=" + pose().pitch()
                                + " bank=" + pose().roll());
                halfRollReleased = 0;
                if (++halfRolls == 2) return true;
            }
        }
        return false;
    }

    static boolean cockpitSnap(Minecraft client, int t) {
        var freeLook = KeyMapping.get("key.flymetothemcoo.free_look");
        if (t == 0) client.player.connection.sendCommand("tp @s 0 90 0 0 0");
        if (t == 10) {
            setup(client, "helicopter");
            AerobaticsClient.settings().enabled = false;
            AerobaticsClient.changed();
            client.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (t == 32) {
            float yaw = pose().yaw() + 62;
            client.player.setYRot(yaw);
            client.player.yRotO = yaw;
            client.player.setXRot(42);
            client.player.xRotO = 42;
        }
        if (t == 38) {
            var camera = client.gameRenderer.mainCamera();
            check(Math.abs(wrapped(camera.yRot() - pose().yaw())) > 35
                            && camera.forwardVector().y() < -.55,
                    "cockpit starts with an intentional yaw and pitch offset");
            AerobaticsClient.settings().enabled = true;
            AerobaticsClient.changed();
        }
        if (t == 49) {
            check(AerobaticsClient.flying(), "helicopter flight is active");
            checkYaw(client, "cockpit snaps to the nose on takeover");
            checkPitch(client, 1, "cockpit pitch also snaps to the airframe");
        }
        if (t == 54) {
            freeLook.setDown(true);
            Probe.mouse(140, 220);
        }
        if (t == 61) {
            check(Math.abs(wrapped(client.gameRenderer.mainCamera().yRot() - pose().yaw())) > 5,
                    "horizontal free look moves independently");
            checkPitch(client, 1, "vertical free look stays aligned with the helicopter");
            freeLook.setDown(false);
        }
        if (t == 67) checkYaw(client, "cockpit snaps back after releasing Alt");
        if (t == 70) Probe.mouse(400, 0);
        if (t == 107) {
            checkYaw(client, "cockpit tracks authoritative helicopter yaw through a turn");
            return true;
        }
        return false;
    }

    private static void checkYaw(Minecraft client, String detail) {
        double error = wrapped(client.gameRenderer.mainCamera().yRot() - pose().yaw());
        check(Math.abs(error) < 2, detail + ", yaw error=" + error);
    }

    private static void checkLook(Minecraft client, int mirror, float yaw, float pitch, String detail) {
        var a = pose();
        Vec3 nose = forward(a), left = right(a), top = nose.cross(left);
        double h = Math.toRadians(yaw), v = Math.toRadians(pitch);
        Vec3 expected = nose.scale(Math.cos(h)*Math.cos(v)).subtract(left.scale(Math.sin(h)*Math.cos(v)))
                .subtract(top.scale(Math.sin(v))).scale(mirror);
        double dot = new Vec3(client.gameRenderer.mainCamera().forwardVector()).dot(expected);
        check(dot > .998, detail+" dot="+dot+" roll="+a.roll()+" pitch="+a.pitch());
    }

    private static int lookStart = -1, bankStage;
    static boolean bankLook(Minecraft client, int t) {
        t = climb(client, t, 120, 150);
        if (t < 24) return false;
        var keys = AerobaticsClient.bindings();
        keys[4].setDown(t >= 24 && t < 130);
        if (t < 130) return false;
        if (t > 400) throw new AssertionError("roll target not reached");
        var alt = KeyMapping.get("key.flymetothemcoo.free_look");
        if (lookStart < 0) {
            int releaseLead = FlyMeCapabilities.aeroAvailable() ? 25 : bankStage == 0 ? 9 : 11;
            boolean roll = Math.abs(pose().roll()) < (bankStage == 0 ? 90 : 180) - releaseLead;
            keys[3].setDown(roll);
            if (!roll) lookStart = t;
            return false;
        }
        int elapsed = t - lookStart;
        if (elapsed == 12) {
            check(Math.abs(Math.abs(pose().roll()) - (bankStage == 0 ? 90 : 180)) < 15, "bank="+pose().roll());
            client.options.setCameraType(CameraType.FIRST_PERSON);
            alt.setDown(true);
            Probe.mouse(0,-200);
        }
        if (elapsed == 19) {
            checkLook(client, 1, 0, -30, "cockpit local up");
            Probe.mouse(300,200);
        }
        if (elapsed == 26) {
            checkLook(client, 1, 45, 0, "cockpit local right");
            client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            Probe.mouse(0,200);
        }
        if (elapsed == 33) {
            checkLook(client, 1, 45, 30, "F5 rear combined");
            client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        if (elapsed == 40) {
            checkLook(client, -1, 45, 30, "F5 front combined");
            alt.setDown(false);
            client.options.setCameraType(CameraType.FIRST_PERSON);
        }
        if (elapsed == 47) {
            checkLook(client, 1, 0, 0, "recentered on nose");
            lookStart = -1;
            return ++bankStage == 2;
        }
        return false;
    }

    private static void checkPitch(Minecraft client, int mirror, String detail) {
        double view = client.gameRenderer.mainCamera().forwardVector().y();
        check(Math.abs(view - mirror * forward(pose()).y()) < .045, detail + ", camera vertical=" + view);
    }
}

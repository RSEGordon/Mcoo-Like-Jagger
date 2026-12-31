package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.integration.GroundProvider;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;

/** Driver's-eye samples from a real integrated server. Inputs take effect after the sample. */
final class GripReplay {
    private static int turnTick = -1;
    private static long lastFrame = -1;
    private static int lastFrameTick, stoppedTick = -1;
    private static final StringBuilder log = new StringBuilder(90000).append(
            "tick,wheel_tick,x,z,yaw,kmh,forward_mps,slip_deg,steer_deg,wheel_deg,ground,reverse,spin,abs,tcs,gas_key,foot_key,s_key,right_key,hand_key,tcs_enabled,fl,fr,rl,rr,lock_bits,contact_bits,left_key,drive_bits,yaw_rate,frame_spin,vx,vz,rpm,gear,redline\n");
    private static boolean backward, sawSpin;
    // The legacy differential probes still compile against the 135 wheel record.
    private static java.lang.reflect.Method yawRate, spinning;
    private static final int ACTION = 175;
    private static int crossing = -1, recovery = -1, slipTicks, tcsTicks;
    private static double lastX, lastZ, distance, actionYaw, actionX, actionZ, recoverySpeed, lastYaw, turn;

    static boolean step(Minecraft mc, int t, String mode) throws Exception {
        boolean brakeEntry = mode.equals("brake_turn_s_entry");
        boolean brakeTurn = mode.equals("brake_turn") || mode.equals("brake_turn_s") || brakeEntry;
        boolean brakeTurnS = mode.equals("brake_turn_s") || brakeEntry;
        boolean test = mode.startsWith("spin_") || brakeTurn;
        boolean fullLock = mode.equals("spin_lock") || mode.equals("spin_power");
        boolean spin = mode.startsWith("spin_") || mode.equals("hold") || mode.equals("tcs");
        var cfg = AerobaticsClient.settings();
        var conn = mc.player.connection;
        if (t == 0) {
            cfg.groundEnabled = cfg.racingHud = true;
            cfg.roadAbs = !mode.equals("noabs");
            cfg.roadTcs = cfg.roadEsc = cfg.counterAssist = cfg.manualGears = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            conn.sendCommand("tp @s 0 -60 0 0 0");
            conn.sendCommand("weather clear");
            conn.sendCommand("forceload add -176 -16 79 239");
        }
        if (t == 60) conn.sendCommand("fill -80 -61 -16 79 -61 111 minecraft:gray_concrete");
        if (t == 62) conn.sendCommand("fill -80 -61 112 79 -61 239 minecraft:gray_concrete");
        // Extend the lane only after the vehicle has approached the next loaded
        // chunks. The integrated server rejects fill commands in distant chunks.
        if (t == 220) conn.sendCommand("fill -80 -61 240 79 -61 367 minecraft:gray_concrete");
        if (t == 260) conn.sendCommand("fill -80 -61 368 79 -61 495 minecraft:gray_concrete");
        if (t == 300) conn.sendCommand("fill -80 -61 496 79 -61 623 minecraft:gray_concrete");
        if (t == 340) conn.sendCommand("fill -80 -61 624 79 -61 751 minecraft:gray_concrete");
        if (t == 380) conn.sendCommand("fill -80 -61 752 79 -61 879 minecraft:gray_concrete");
        if (t == 64) conn.sendCommand("fill -176 -61 -16 -81 -61 239 minecraft:gray_concrete");
        if (t == 75) conn.sendCommand("flymetothemcoo proxy def "
                + System.getProperty("lab.vehicle", "ford_mustang_65:mustang_65"));
        if (t < 120) return false;
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        var g = FlyMeApi.currentGroundStatus().orElseThrow();
        // Match the test entry speed, even when different versions of the pack
        // accelerate at different rates. Do not start an under-speed run.
        if (turnTick < 0 && t >= 225 && g.forwardSpeedMps() >= 27) {
            turnTick = t;
            System.out.println("[LAB] turn t=" + t + " speed=" + g.forwardSpeedMps() + " z=" + pose.z());
        }
        boolean customVehicle = !System.getProperty("lab.vehicle", "ford_mustang_65:mustang_65")
                .equals("ford_mustang_65:mustang_65");
        if (turnTick < 0 && (t >= 380 || pose.z() > (customVehicle ? 240 : 193))) {
            Files.writeString(Path.of("partial.csv"),log);
            throw new AssertionError("slow entry at t=" + t + " v=" + g.forwardSpeedMps() + " z=" + pose.z());
        }
        int k = turnTick < 0 ? -1 : t - turnTick;
        var frame = FlyMeApi.getGroundWheelTelemetry(mc.player.getVehicle().getId(),1).orElse(null);
        var state = GroundProvider.telemetry();
        // FlyMe 155 publishes wheel frames in DRIFT/SPIN only. A stationary
        // Mustang stays in GRIP until the original t=120 throttle actually moves it.
        if (yawRate == null && t < 132 && (frame == null || state.serverSpin() == null)) {
            AerobaticsClient.controls().ground.drive.setDown(true);
            return false;
        }
        if (frame != null && frame.physicsTick() != lastFrame) {
            lastFrame = frame.physicsTick();
            lastFrameTick = t;
        }
        // The server stops sending wheel data after the vehicle stops. Require
        // authoritative recovery *before* the channel goes idle and keep watching
        // the actual vehicle and assist flags for the rest of the braking test.
        boolean stopped = Math.abs(g.forwardSpeedMps()) < .1 && !g.reversing()
                && state.interventions() == 0;
        if (frame == null && (mode.equals("spin_hold") || mode.equals("spin_tcs")
                || mode.equals("spin_coast"))
                && k > ACTION && !Boolean.TRUE.equals(state.serverSpin())) {
            if (recovery < 0) {
                recovery = k;
                recoverySpeed = g.forwardSpeedMps();
            }
            if (k >= (mode.equals("spin_coast") ? 350 : 230)) {
                saveSamples();
                validateSpin(mode, g.forwardSpeedMps(), false, 0);
                return true;
            }
            return false;
        }
        if (brakeTurnS && k >= ACTION + 20) {
            double yawDelta = Math.abs(Math.IEEEremainder(pose.yaw() - actionYaw, 360));
            System.out.println("[LAB] brake_turn_s yaw=" + yawDelta + " speed=" + g.forwardSpeedMps()
                    + " brake=" + g.braking() + " spin=" + state.serverSpin());
            if (yawDelta < 4 || Boolean.TRUE.equals(state.serverSpin()))
                throw new AssertionError("S brake cancelled steering or lost the vehicle state");
            return true;
        }
        if (brakeTurnS && k == ACTION + 5) {
            double yawDelta = Math.abs(Math.IEEEremainder(pose.yaw() - actionYaw, 360));
            System.out.println("[LAB] brake_turn_s_early yaw=" + yawDelta + " speed=" + g.forwardSpeedMps()
                    + " brake=" + g.braking() + " spin=" + state.serverSpin()
                    + " interventions=" + state.interventions() + " wheelFrame=" + state.wheelFrame());
        }
        if (frame == null && (mode.equals("spin_brake") && recovery > ACTION || brakeTurn && stopped)) {
            if (stoppedTick == -1) {
                stoppedTick = k;
                System.out.println("[LAB] stopped, wheel channel idle k=" + k);
            }
            if (k < 230) return false;
            saveSamples();
            if (brakeTurn) {
                saveSamples();
                double yawDelta = Math.abs(Math.IEEEremainder(pose.yaw() - actionYaw, 360));
                System.out.println("[LAB] brake_turn yaw=" + yawDelta + " speed=" + g.forwardSpeedMps()
                        + " brake=" + g.braking() + " spin=" + state.serverSpin());
                if (yawDelta < 4 || Math.abs(g.forwardSpeedMps()) > .5
                        || Boolean.TRUE.equals(state.serverSpin()))
                    throw new AssertionError("brake cancelled steering or failed to stop");
                return true;
            }
            validateSpin(mode, g.forwardSpeedMps(), false, 0);
            return true;
        }
        // A powered run is in GRIP during the straight-line warm-up. The wheel
        // channel starts only after the turn enters DRIFT/SPIN, so keep W held
        // and wait for the first authoritative frame instead of failing early.
        if (frame == null && turnTick < 0 && spin) {
            var keys = AerobaticsClient.controls().ground;
            keys.drive.setDown(true);
            keys.steerRight.setDown(false);
            keys.handbrake.setDown(false);
            return false;
        }
        // The first dynamic frame can arrive a few client ticks after the turn
        // command. Keep the W-hold action alive during that publication gap.
        if (frame == null && turnTick >= 0 && mode.equals("spin_power") && k < 8) {
            var keys = AerobaticsClient.controls().ground;
            keys.drive.setDown(true);
            keys.steerRight.setDown(true);
            keys.handbrake.setDown(false);
            return false;
        }
        // Ordinary braking deliberately uses FlyMe's grip path, which does not publish the
        // dynamic four-wheel frame. Keep recording the authoritative vehicle state until it
        // stops instead of treating that expected channel transition as a telemetry failure.
        if ((frame == null || state.serverSpin() == null) && brakeTurn) {
            if (k == ACTION) actionYaw = pose.yaw();
            applyBrakeTurnInputs(mc, k, brakeTurnS, brakeEntry);
            return false;
        }
        if (frame == null && mode.equals("spin_power") && k >= 20
                && !Boolean.TRUE.equals(state.serverSpin())) {
            saveSamples();
            if (g.forwardSpeedMps() < 20) throw new AssertionError("unstable power turn");
            System.out.println("[LAB] spin_power recovered without wheel channel k=" + k
                    + " speed=" + g.forwardSpeedMps());
            return true;
        }
        if (frame == null || state.serverSpin() == null) {
            Files.writeString(Path.of("partial.csv"),log);
            throw new AssertionError("missing wheel data t=" + t + " k=" + k + " speed=" + g.forwardSpeedMps()
                    + " age=" + (t-lastFrameTick) + " last=" + lastFrame + " raw=" + (frame!=null)
                    + " spin=" + state.serverSpin() + " interventions=" + state.interventions());
        }
        if (yawRate == null) {
            System.out.println("[LAB] first wheel frame t=" + t + " speed=" + g.forwardSpeedMps());
            yawRate = frame.getClass().getMethod("yawRateDegPerSec");
            spinning = frame.getClass().getMethod("spinning");
        }
        if (!AerobaticsClient.driving() || !pose.instanceId().equals(g.instanceId())
                || (!brakeTurn && !customVehicle && !mc.level.getBlockState(BlockPos.containing(pose.x(), -61, pose.z()))
                        .is(Blocks.CONCRETE.gray()))) {
            Files.writeString(Path.of("partial.csv"),log);
            throw new AssertionError("missing control, telemetry or concrete at " + k + " position " + pose.x()+","+pose.z());
        }
        if (!brakeTurnS && (g.reversing() || g.launchCharge()>.01))
            throw new AssertionError("reverse or launch at " + k);
        if (spin && k>5 && g.forwardSpeedMps() < -1) backward = true;
        sawSpin |= state.serverSpin();
        if (mode.equals("spin_lock") && (k == 48 || k == 56 || k == 66 || k == 76 || k == 133)) Probe.shot(mc);
        boolean gas = spin ? mode.equals("tcs") || k<155 || k>=190
                : brakeTurn ? k < ACTION : k<0 || mode.equals("power");
        boolean foot = k>=0 && (mode.equals("foot") || mode.equals("noabs"));
        boolean s = k>=0 && mode.equals("s");
        boolean right = k>=0 && !backward && !brakeTurn,
                hand = spin && (!mode.equals("spin_coast") || k < ACTION + 35)
                        && k>=5 && !backward;
        cfg.roadTcs = mode.equals("tcs") && k>=155;
        boolean left = false;
        if (test) {
            if (!brakeTurn) gas = k < ACTION || !mode.equals("spin_hold") && !mode.equals("spin_brake")
                    && !mode.equals("spin_coast");
            cfg.roadTcs = mode.equals("spin_tcs") && k >= ACTION;
            foot = mode.equals("spin_brake") && k >= ACTION;
            foot |= brakeTurn && !brakeTurnS && k >= ACTION;
            s = brakeTurnS && k >= ACTION && k < ACTION + 20;
            left = mode.equals("spin_left") && k >= ACTION && k < ACTION+25;
            left |= brakeTurn && k >= (brakeEntry ? ACTION : ACTION-60) && k < ACTION+80;
            right |= mode.equals("spin_right") && k >= ACTION && k < ACTION+25;
            if (fullLock) {
                right = k >= 0;
                hand = mode.equals("spin_lock") && k >= 5 && !backward;
            }
        }
        var keys = AerobaticsClient.controls().ground;
        keys.steerLeft.setDown(left);
        keys.drive.setDown(gas); keys.steerRight.setDown(right); keys.reverse.setDown(s);
        keys.footbrake.setDown(foot); keys.handbrake.setDown(hand);
        log.append(t).append(',').append(frame.physicsTick()).append(',').append(pose.x()).append(',').append(pose.z())
            .append(',').append(pose.yaw()).append(',').append(Math.hypot(pose.velocityX(),pose.velocityZ())*72)
            .append(',').append(g.forwardSpeedMps()).append(',').append(g.driftAngleDeg()).append(',').append(g.wheelSteerDeg())
            .append(',').append(g.wheelSpinDeg()).append(',').append(g.onGround()?1:0).append(',').append(g.reversing()?1:0)
            .append(',').append(state.serverSpin()?1:0).append(',').append(state.interventions()&1).append(',').append((state.interventions()>>1)&1)
            .append(',').append(gas?1:0).append(',').append(foot?1:0).append(',').append(s?1:0).append(',').append(right?1:0)
            .append(',').append(hand?1:0).append(',').append(cfg.roadTcs?1:0);
        int locks=0, contacts=0, drives=0;
        float peak=0;
        for (int i=0; i<4; i++) {
            var w=frame.wheels().get(i);
            if (w.driven()) {
                drives |= 1<<i;
                peak = Math.max(peak,w.slipRatio());
            } else if (test && backward && !hand && w.slipRatio()>.05) throw new AssertionError("undriven tyre spin");
            if (w.locked()) locks |= 1<<i;
            if (w.grounded()) contacts |= 1<<i;
            log.append(',').append(w.slipRatio());
        }
        if (drives != (mode.equals("spin_fwd") ? 3 : mode.equals("spin_awd") ? 15 : 12))
            throw new AssertionError("wrong drive bitmask: "+drives);
        log.append(',').append(locks).append(',').append(contacts).append(',').append(left?1:0).append(',').append(drives)
            .append(',').append(yawRate.invoke(frame)).append(',').append((boolean) spinning.invoke(frame)?1:0)
            .append(',').append(pose.velocityX()*20).append(',').append(pose.velocityZ()*20)
            .append(',').append(state.rpm()).append(',').append(state.gear()).append(',').append(state.redline()).append('\n');
        if (test) {
            double heading=Math.toRadians(pose.yaw());
            if (backward && crossing<0 && g.forwardSpeedMps()>=0) crossing=k;
            if (crossing>=0 && k>crossing && k<=ACTION) {
                distance+=(pose.z()-lastZ)*Math.cos(heading)-(pose.x()-lastX)*Math.sin(heading);
                if (state.serverSpin() && g.forwardSpeedMps()>1 && peak>.2) slipTicks++;
            }
            lastX=pose.x(); lastZ=pose.z();
            if (k==ACTION) { actionYaw=pose.yaw(); actionX=lastX; actionZ=lastZ; }
            if (k>ACTION) turn+=Math.IEEEremainder(pose.yaw()-lastYaw,360);
            lastYaw=pose.yaw();
            if (k>ACTION && recovery<0 && !state.serverSpin()) { recovery=k; recoverySpeed=g.forwardSpeedMps(); }
            if (k>ACTION && (state.interventions()&2)!=0) tcsTicks++;
        }
        if (k < (spin ? 230 : brakeTurn ? 260 : 30)) return false;
        saveSamples();
        if (brakeTurn) {
            double yawDelta = Math.abs(Math.IEEEremainder(pose.yaw() - actionYaw, 360));
            System.out.println("[LAB] brake_turn yaw=" + yawDelta + " speed=" + g.forwardSpeedMps()
                    + " brake=" + g.braking() + " spin=" + state.serverSpin());
            if (yawDelta < 4 || Math.abs(g.forwardSpeedMps()) > .5 || state.serverSpin())
                throw new AssertionError("brake cancelled steering or failed to stop");
            return true;
        }
        if (mode.equals("spin_power")) {
            // Stock Mustang on dry concrete settles into a powered turn without a flick.
            if (backward || sawSpin || g.forwardSpeedMps()<20) throw new AssertionError("unstable power turn");
            return true;
        }
        if (spin && (!backward || !sawSpin)) throw new AssertionError("missing spin");
        if (fullLock) {
            if (peak < .2 || !state.serverSpin()) throw new AssertionError("lost sustained wheelspin");
            return true;
        }
        if (test && !mode.equals("spin_reference")) validateSpin(mode, g.forwardSpeedMps(), state.serverSpin(), peak);
        return true;
    }

    private static void saveSamples() throws java.io.IOException {
        // Keep the original relative time axis when the run-up takes longer.
        var csv = new StringBuilder();
        for (String row : log.toString().split("\n")) {
            if (Character.isDigit(row.charAt(0))) {
                int comma = row.indexOf(',');
                csv.append(Integer.parseInt(row.substring(0, comma)) - turnTick).append(row.substring(comma));
            } else csv.append(row);
            csv.append('\n');
        }
        Files.writeString(Path.of("grip.csv"),csv);
    }

    private static void validateSpin(String mode, double speed, boolean serverSpin, float peak) {
        if (!backward || !sawSpin) throw new AssertionError("missing spin");
        double side=-(lastX-actionX)*Math.cos(Math.toRadians(actionYaw))-(lastZ-actionZ)*Math.sin(Math.toRadians(actionYaw));
        System.out.println("[LAB] "+mode+" crossing="+crossing+" projection="+distance+" slipTicks="+slipTicks
                +" recovered="+recovery+" speedAtRecovery="+recoverySpeed+" tcs="+tcsTicks+" yaw="+turn+" side="+side+" v="+speed);
        if (crossing<0 || distance<2 || slipTicks<12) throw new AssertionError("missing powered motion under slip");
        if (mode.equals("spin_hold") || mode.equals("spin_tcs")) {
            if (recovery<0 || recoverySpeed<=.5 || mode.equals("spin_tcs") && tcsTicks==0)
                throw new AssertionError("no rolling recovery");
        } else if (mode.equals("spin_coast")) {
            if (serverSpin || Math.abs(speed)>.5) throw new AssertionError("slide coast did not settle");
        } else if (mode.equals("spin_brake")) {
            if (serverSpin || Math.abs(speed)>.2) throw new AssertionError("failed to brake");
        } else if (mode.equals("spin_left") || mode.equals("spin_right")) {
            int sign=mode.equals("spin_left") ? -1 : 1;
            if (turn*sign<4 || side*sign<.2) throw new AssertionError("steering had no effect on path");
        } else if (speed<2 || !serverSpin || peak<.2) throw new AssertionError("lost power or slip");
    }

    private static void applyBrakeTurnInputs(Minecraft mc, int k, boolean brakeTurnS, boolean brakeEntry) {
        var keys = AerobaticsClient.controls().ground;
        keys.drive.setDown(k < ACTION);
        keys.steerRight.setDown(false);
        keys.steerLeft.setDown(k >= (brakeEntry ? ACTION : ACTION - 60) && k < ACTION + 80);
        keys.footbrake.setDown(!brakeTurnS && k >= ACTION);
        keys.reverse.setDown(brakeTurnS && k >= ACTION && k < ACTION + 20);
        keys.handbrake.setDown(false);
    }
}

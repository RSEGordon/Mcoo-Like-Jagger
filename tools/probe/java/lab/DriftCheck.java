package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.GroundVehicleStatus;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.control.SlideMonitor;
import dev.mcoo.aerobatics.integration.GroundProvider;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import com.mojang.blaze3d.platform.InputConstants;

final class DriftCheck {
    private static int entered = -1;
    private static float entrySpeed;
    private static boolean rawThrottle;
    static boolean surface(Minecraft mc, int t, String profile) {
        var commands = mc.player.connection;
        boolean nativeDrive = profile.endsWith("_native");
        boolean raw = profile.endsWith("_raw");
        if (t == 0) {
            if (raw) {
                if (!FlyMeApi.registerGroundControlProvider((ctx, sink) -> {
                    if (!sink.requestDrift()) return false;
                    sink.set(rawThrottle ? 1 : 0, 0, false, false);
                    return true;
                }, dev.flymetothemcoo.api.ProviderMetadata.of("aero_lab","Surface probe","1")))
                    throw new AssertionError("raw provider registration");
            } else if (!nativeDrive) AerobaticsClient.settings().groundEnabled = true;
            commands.sendCommand("tp @s 0 -60 0 0 0");
            commands.sendCommand("weather clear");
            commands.sendCommand("forceload add -8 0 8 240");
        }
        if (t == 60) {
            commands.sendCommand("fill -6 -61 -4 6 -61 119 minecraft:gray_concrete");
            commands.sendCommand("fill -6 -61 120 6 -61 239 minecraft:" + (profile.startsWith("sand") ? "sand" : "gravel"));
        }
        if (t == 75) commands.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        if (t < 120) return false;
        if (t > 400) throw new AssertionError("did not cross the surface");
        if (raw) rawThrottle = true;
        else if (nativeDrive) KeyMapping.get("key.flymetothemcoo.pitch_down").setDown(true);
        else AerobaticsClient.controls().ground.drive.setDown(true);
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        float v = FlyMeApi.currentGroundStatus().orElseThrow().forwardSpeedMps();
        if (entered < 0 && pose.z() >= 120) {
            entered = t;
            entrySpeed = v;
            if (v < 24 || Math.abs(pose.x()) > 4) throw new AssertionError("approach "+v+" x="+pose.x());
        }
        if (entered < 0) return false;
        int elapsed = t - entered;
        if (elapsed % 10 == 0) System.out.println("[LAB] "+profile+" tick="+elapsed+" z="+pose.z()+" v="+v);
        if (elapsed == 20) {
            Probe.shot(mc);
            if (!profile.equals("gravel_stock") && v > entrySpeed - 2) throw new AssertionError("too little rolling loss");
        }
        if (v < 3 || v > entrySpeed + 2) throw new AssertionError("invalid transition "+v);
        return elapsed >= 40;
    }

    private static int spunAt;
    private static float maxSlip;
    private static int handTicks, sustained, longest;
    private static boolean sawLimit, sawSpin, handEntry, serverSpun;
    private static final SlideMonitor monitor = new SlideMonitor();
    private static final StringBuilder trace = new StringBuilder(
            "tick,drive_key,right_key,hand_key,forward_mps,slip_deg,hand_active,drifting,reversing,grounded\n");

    private static void record(int tick, GroundVehicleStatus car, boolean last) throws java.io.IOException {
        var keys = AerobaticsClient.controls().ground;
        trace.append(tick).append(',').append(keys.drive.isDown()).append(',').append(keys.steerRight.isDown())
                .append(',').append(keys.handbrake.isDown()).append(',').append(car.forwardSpeedMps())
                .append(',').append(car.driftAngleDeg()).append(',').append(car.handbraking())
                .append(',').append(car.drifting()).append(',').append(car.reversing()).append(',').append(car.onGround()).append('\n');
        if (last) java.nio.file.Files.writeString(java.nio.file.Path.of("drift.csv"), trace);
    }

    static boolean driftEntry(Minecraft mc, int t, boolean hand) throws java.io.IOException {
        if (t == 0) {
            var cfg = AerobaticsClient.settings();
            cfg.groundEnabled = cfg.racingHud = true;
            cfg.roadEsc = cfg.counterAssist = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("weather clear");
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if (t < 55) return false;
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        var keys = AerobaticsClient.controls().ground;
        boolean pulling = hand && t >= 160 && t < 170;
        keys.drive.setDown(!pulling && t < 250);
        keys.steerRight.setDown(t >= 160 && t < 240);
        keys.handbrake.setDown(pulling);
        record(t,car,t==305);
        float slip = Math.abs(car.driftAngleDeg());
        if (!AerobaticsClient.driving() || !Float.isFinite(slip) || car.reversing())
            throw new AssertionError("invalid drift sample at " + t);
        if (t == 160 && (car.forwardSpeedMps()<18 || slip>2)) throw new AssertionError("entry speed or angle");
        if (car.handbraking()) handTicks++;
        if (car.handbraking() && car.drifting() && slip >= 8) handEntry = true;
        if (hand && t < 160 && car.drifting()) throw new AssertionError("drift before handbrake");
        if (t >= 160) maxSlip = Math.max(maxSlip, slip);
        if (t >= 176 && t < 240 && car.drifting() && !car.handbraking() && slip >= 8 && car.forwardSpeedMps() > 7) {
            longest = Math.max(longest, ++sustained);
        } else sustained = 0;
        if (t == 169 || t == 207 || t == 295) Probe.shot(mc);
        if (t < 305) return false;
        System.out.println("[LAB] drift entry: handTicks="+handTicks+" peak="+maxSlip+" sustained="+longest+" exit="+slip);
        if (hand ? !handEntry || handTicks < 3 || handTicks > 16 : handTicks != 0) throw new AssertionError("wrong brake input");
        if (longest < 20 || maxSlip < 15 || maxSlip >= 75 || slip > 4 || car.handbraking())
            throw new AssertionError("slide or recovery");
        return true;
    }

    static boolean spin(Minecraft mc, int t) throws java.io.IOException {
        if (t == 0) {
            var cfg = AerobaticsClient.settings();
            cfg.groundEnabled = cfg.racingHud = true;
            cfg.roadEsc = cfg.counterAssist = false;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if (t < 55) return false;
        var keys = AerobaticsClient.controls().ground;
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        float slip = Math.abs(car.driftAngleDeg());
        maxSlip = Math.max(maxSlip,slip);
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        double speed = Math.hypot(pose.velocityX(),pose.velocityZ())*20;
        var spin = GroundProvider.telemetry().serverSpin();
        if (Boolean.TRUE.equals(spin)) serverSpun = true;
        var motion = monitor.update(car.onGround(),car.reversing(),speed,car.forwardSpeedMps(),car.driftAngleDeg(),spin);
        if (motion == SlideMonitor.State.LIMIT && !sawLimit) {
            sawLimit = true;
            Probe.shot(mc);
        }
        if (motion == SlideMonitor.State.SPIN) sawSpin = true;
        if (spunAt == 0 && car.forwardSpeedMps() < -1 && !car.reversing()) spunAt = t;
        keys.drive.setDown(spunAt == 0);
        keys.steerRight.setDown(t >= 160 && spunAt == 0);
        keys.handbrake.setDown(t >= 165 && spunAt == 0);
        record(t,car,t==360);
        if (t%10 == 0) System.out.println("[LAB] spin " + t + " forward=" + car.forwardSpeedMps() + " slip=" + slip);
        if (spunAt > 0 && t == spunAt+2) Probe.shot(mc);
        if (t == 290 && (spunAt == 0 || maxSlip < 75)) throw new AssertionError("no spin, peak=" + maxSlip);
        if (t < 360) return false;
        if (!sawLimit || !sawSpin || motion != SlideMonitor.State.NORMAL)
            throw new AssertionError("missing slide warning, spin or recovery");
        if (speed > .2 || Math.abs(car.forwardSpeedMps()) > .2f || car.reversing()) throw new AssertionError("failed to settle");
        if (GroundProvider.supportsWheels() && (!serverSpun || !Boolean.FALSE.equals(spin)))
            throw new AssertionError("server spin feedback or recovery missing");
        System.out.println("[LAB] spun at " + spunAt + " peak=" + maxSlip + " server=" + serverSpun);
        return true;
    }

    private static double entryYaw, entryX, entryZ;
    private static int frontLockTicks;
    static boolean brakeTurn(Minecraft mc, int t, String profile) {
        if (t == 0) {
            var cfg = AerobaticsClient.settings();
            cfg.groundEnabled = cfg.roadAbs = true;
            cfg.roadTcs = cfg.roadEsc = cfg.counterAssist = false;
            mc.player.connection.sendCommand("weather clear");
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if (t < 55) return false;
        var keys = AerobaticsClient.controls().ground;
        keys.drive.setDown(t < 160 || profile.equals("turn_power"));
        keys.steerRight.setDown(t >= 160);
        keys.footbrake.setDown(t >= 160 && profile.equals("turn_foot"));
        keys.reverse.setDown(t >= 160 && profile.equals("turn_s"));
        if (t < 160) return false;
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        if (t == 160) {
            entrySpeed = car.forwardSpeedMps();
            entryYaw = pose.yaw(); entryX = pose.x(); entryZ = pose.z();
            if (entrySpeed < 25) throw new AssertionError("entry speed=" + entrySpeed);
        }
        var wheels = FlyMeApi.getGroundWheelTelemetry(mc.player.getVehicle().getId(), 1).orElseThrow().wheels();
        if (wheels.get(0).locked() || wheels.get(1).locked()) frontLockTicks++;
        if ((GroundProvider.interventions() & 1) != 0) absTicks++;
        if (car.handbraking() || car.reversing()) throw new AssertionError("unexpected handbrake or reverse");
        if (t < 176) return false;
        double yaw = Mth.wrapDegrees(pose.yaw() - entryYaw);
        double chord = Math.hypot(pose.x() - entryX, pose.z() - entryZ);
        System.out.println("[LAB] " + profile + " speed=" + entrySpeed + "->" + car.forwardSpeedMps()
                + " yaw=" + yaw + " chord=" + chord + " frontLock=" + frontLockTicks + " ABS=" + absTicks);
        if (yaw < 15 || chord < 8) throw new AssertionError("turn-in too weak");
        if ((profile.equals("turn_foot") || profile.equals("turn_s")) && car.forwardSpeedMps() > entrySpeed-3)
            throw new AssertionError("braking ineffective");
        return true;
    }

    private static double lastYaw, tapMin, holdTurn;
    static boolean countersteer(Minecraft mc, int t) {
        if (t == 0) {
            var cfg = AerobaticsClient.settings();
            cfg.groundEnabled = true;
            cfg.roadEsc = cfg.counterAssist = cfg.roadTcs = false;
            mc.player.connection.sendCommand("weather clear");
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if (t < 55) return false;
        var keys = AerobaticsClient.controls().ground;
        keys.drive.setDown(t < 310);
        keys.steerRight.setDown(t >= 160 && t < 200 || t >= 235 && t < 275);
        keys.steerLeft.setDown(t >= 200 && t < 202 || t >= 275 && t < 305);
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        double yaw = FlyMeApi.currentVehicleAttitude().orElseThrow().yaw();
        double delta = Mth.wrapDegrees(yaw-lastYaw);
        lastYaw = yaw;
        if (t == 200 || t == 275) {
            System.out.println("[LAB] counter entry " + t + " slip=" + car.driftAngleDeg());
            if (!car.drifting() || car.driftAngleDeg() < 8) throw new AssertionError("not sliding");
        }
        if (t > 200 && t <= 225) tapMin = Math.min(tapMin,delta);
        if (t == 225 && Math.abs(car.driftAngleDeg()) > 4) throw new AssertionError("tap recovery");
        if (t > 275 && t <= 305) holdTurn += delta;
        if (t < 315) return false;
        System.out.println("[LAB] counter tapMin=" + tapMin + " holdTurn=" + holdTurn);
        if (tapMin < -.25 || holdTurn > -10) throw new AssertionError("tap snap or blocked transition");
        return true;
    }

    private static int absTicks, tcsTicks, wheelSamples;
    private static float peakDriveSlip;
    private static long lastSample = -1;
    static boolean assists(Minecraft mc, int t) {
        var cfg = AerobaticsClient.settings();
        var commands = mc.player.connection;
        if (t == 0) {
            cfg.groundEnabled = cfg.racingHud = cfg.roadTcs = cfg.roadAbs = true;
            commands.sendCommand("tp @s 0 -60 0 0 0");
            commands.sendCommand("forceload add -8 0 8 240");
        }
        if (t == 60) commands.sendCommand("fill -6 -61 -4 6 -61 239 minecraft:blue_ice");
        if (t == 75) commands.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        if (t < 120) return false;
        var keys = AerobaticsClient.controls().ground;
        keys.drive.setDown(t < 215);
        keys.footbrake.setDown(t >= 215 && t < 330);
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        int id = mc.player.getVehicle().getId();
        var frame = FlyMeApi.getGroundWheelTelemetry(id, 1).orElse(null);
        if (frame != null && frame.physicsTick() != lastSample) {
            if (frame.entityId() != id || frame.physicsTick() < lastSample || frame.wheels().size() != 4
                    || frame.wheels().get(0).driven() || !frame.wheels().get(2).driven()
                    || FlyMeApi.getGroundWheelTelemetry(mc.player.getId(), 1).isPresent())
                throw new AssertionError("invalid wheel feedback");
            wheelSamples++;
            lastSample = frame.physicsTick();
            if (t < 215) for (var wheel : frame.wheels()) {
                if (wheel.grounded() && wheel.driven()) peakDriveSlip = Math.max(peakDriveSlip, wheel.slipRatio());
            }
        }
        int flags = GroundProvider.interventions();
        if ((flags & 1) != 0 && t > 215 && ++absTicks == 6) Probe.shot(mc);
        if ((flags & 2) != 0 && t < 215 && ++tcsTicks == 6) Probe.shot(mc);
        if (t == 320) Probe.shot(mc);
        if (t % 20 == 0) System.out.println("[LAB] tyres " + t + " v=" + car.forwardSpeedMps()
                + " frames=" + wheelSamples + " abs=" + absTicks + " tcs=" + tcsTicks
                + " peakDriveSlip=" + peakDriveSlip);
        if (car.reversing() || car.handbraking()) throw new AssertionError("wrong brake channel");
        if (t == 215 && car.forwardSpeedMps() < 5) throw new AssertionError("TCS blocked acceleration");
        if (t == 340) {
            if (wheelSamples < 60 || absTicks == 0 || Math.abs(car.forwardSpeedMps()) > .1)
                throw new AssertionError("missing wheel frames, ABS or stop");
            // Newer packs can accelerate on ice without exceeding the traction
            // threshold. spin_tcs separately requires real slip AND intervention.
            if ((peakDriveSlip > .16f) != (tcsTicks > 0))
                throw new AssertionError("traction control disagrees with measured slip " + peakDriveSlip);
            System.out.println("[LAB] ice ABS=" + absTicks + " TCS=" + tcsTicks + " peakDriveSlip=" + peakDriveSlip);
            cfg.groundEnabled = false;
            AerobaticsClient.changed();
        }
        if (t < 365) return false;
        if (frame != null || GroundProvider.interventions() != 0) throw new AssertionError("stale wheel frame");
        if (AerobaticsClient.driving()) throw new AssertionError("HUD took control of native driving");
        KeyMapping.get("key.flymetothemcoo.pitch_down").setDown(t < 415);
        if (t == 410) {
            if (car.forwardSpeedMps() < 2) throw new AssertionError("native throttle not working");
            Probe.shot(mc);
        }
        if (t == 420) cfg.racingHud = false;
        if (t == 430) Probe.shot(mc);
        return t >= 440;
    }

    static boolean pedals(Minecraft mc, int t) {
        if (t == 0) {
            AerobaticsClient.settings().groundEnabled = true;
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if (t < 55) return false;
        if (!AerobaticsClient.driving()) throw new AssertionError("not driving");
        var keys = AerobaticsClient.controls().ground;
        var car = FlyMeApi.currentGroundStatus().orElseThrow();
        if (t == 55 || t == 95 || t == 160 || t == 280) {
            boolean held = t == 55 || t == 160;
            KeyMapping.set(InputConstants.Type.KEYSYM.getOrCreate(340), held);
            if (keys.footbrake.isDown() != held || keys.handbrake.isDown() || mc.options.keyShift.isDown())
                throw new AssertionError("foot brake routing");
        }
        keys.drive.setDown(t >= 65 && t < 160);
        keys.reverse.setDown(t >= 285 && t < 315);
        if (t == 90 || t == 160 || t == 265 || t == 310)
            System.out.println("[LAB] pedal " + t + " speed=" + car.forwardSpeedMps() + " charge=" + car.launchCharge());
        if (t == 90 && (car.launchCharge() < .2f || car.handbraking())) throw new AssertionError("foot launch");
        if (t == 160 && car.forwardSpeedMps() < 8) throw new AssertionError("no acceleration");
        if (t > 165 && t < 280 && (car.reversing() || car.handbraking() || car.forwardSpeedMps() < -.05f))
            throw new AssertionError("brake reversed or drifted");
        if (t == 265 && Math.abs(car.forwardSpeedMps()) > .1f) throw new AssertionError("not stopped");
        if (t == 310 && car.forwardSpeedMps() >= -.5f) throw new AssertionError("S reverse");
        return t >= 316;
    }

    static boolean drivePacks(Minecraft mc,int t) throws Exception {
        String[] ids={"jurassic_park_jeep:jurassic_park_jeep","silvia_s15:mona","ford_mustang_65:mustang_65","ford_mustang_65_race:mustang_65_race"};
        if(t==0) mc.player.connection.sendCommand("fill -35 -61 -35 35 -61 60 minecraft:stone");
        if(t%120==1) mc.player.connection.sendCommand("tp @s 0 -60 0 0 0");
        if(t<15) return false;
        int i=(t-15)/120, n=(t-15)%120;
        if(i>=ids.length) return true;
        var cfg=AerobaticsClient.settings();
        if(n==0) {
            cfg.groundEnabled=true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("flymetothemcoo proxy def "+ids[i]);
        }
        if(n==55) {
            var d=FlyMeApi.currentDifferential().orElseThrow();
            if(!FlyMeApi.currentGroundStatus().orElseThrow().definitionId().equals(ids[i]) || d.front()!=(i==0?.45f:0)) throw new AssertionError(ids[i]);
            System.out.println("[LAB] DRIVE "+ids[i]+" "+d);
            dev.hiore.adapter262.HiOreScreenRegistry.open("flymetothemcoo:garage");
        }
        if(n==59) {
            var garage=mc.gui.screen();
            garage.getClass().getMethod("showDefinition",String.class,String.class).invoke(garage,ids[i],FlyMeApi.currentGroundStatus().orElseThrow().instanceId());
        }
        if(n==62) GarageCheck.click((dev.hiore.components.OreButton)GarageCheck.field(GarageCheck.field(mc.gui.screen(),"warehouseTab"),"tuningButton"),.5f);
        if(n==65) Probe.shot(mc);
        if(n==67) {
            var field=AerobaticsScreen.class.getDeclaredField("host");
            field.setAccessible(true);
            var host=(dev.hiore.adapter262.HiOreHost)field.get(mc.gui.screen());
            var sliders=HubCheck.descendants(host.scene().root()).filter(dev.hiore.components.OreSlider.class::isInstance)
                    .map(dev.hiore.components.OreSlider.class::cast).toList();
            if(sliders.size()!=(i==0?8:7)) throw new AssertionError("drive sliders");
            for(var slider:sliders.subList(0,sliders.size()-5)) {
                var b=slider.bounds();
                float x=b.x()+b.width()*.35f, y=b.y()+b.height()*.5f;
                if(!slider.pointerDown(x,y)) throw new AssertionError("disabled drive slider");
                slider.pointerUp(x,y);
            }
        }
        if(n==70) {
            var host = (dev.hiore.adapter262.HiOreHost) GarageCheck.field(mc.gui.screen(), "host");
            var save = HubCheck.descendants(host.scene().root())
                    .filter(dev.hiore.components.OreButton.class::isInstance).toList().getLast();
            GarageCheck.click(save, .5f);
            cfg.groundDistance=-3;
        }
        if(n==74) mc.gui.setScreen(null);
        if(n>=74) {
            var keys=AerobaticsClient.groundBindings();
            keys[0].setDown(n<94);
            keys[4].setDown(n<94);
        }
        if(n==91) {
            Probe.shot(mc);
            var d=FlyMeApi.currentDifferential().orElseThrow();
            var uuid=mc.player.getVehicle().getUUID();
            var server=mc.getSingleplayerServer();
            var applied=server.submit(()->{
                try {
                    var r=Class.forName("dev.flymetothemcoo.adapter262.server.VehicleRuntimeRegistry").getDeclaredField("RUNTIMES");
                    r.setAccessible(true);
                    var runtime=((java.util.Map<?,?>)r.get(null)).get(uuid);
                    var sf=runtime.getClass().getDeclaredField("solver"); sf.setAccessible(true);
                    var solver=sf.get(runtime);
                    var df=solver.getClass().getDeclaredField("differential"); df.setAccessible(true);
                    var actual=df.get(solver);
                    float[] values=new float[3];
                    String[] names={"front","accel","coast"};
                    for(int k=0;k<3;k++) values[k]=(float)actual.getClass().getMethod(names[k]).invoke(actual);
                    return values;
                } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
            }).join();
            if(Math.abs(cfg.powerLock)<.001 || Math.abs(applied[1]-d.accel()-.35*cfg.powerLock)>.001
                    || Math.abs(applied[2]-d.coast()-.35*cfg.coastLock)>.001
                    || Math.abs(applied[0]-d.front()-.2*cfg.frontBias)>.001) throw new AssertionError("server drive mismatch");
            System.out.println("[LAB] applied "+java.util.Arrays.toString(applied));
            var frame=FlyMeApi.getGroundWheelTelemetry(mc.player.getVehicle().getId(),1).orElseThrow();
            System.out.println("[LAB] POSITION "+FlyMeApi.currentVehicleAttitude().orElseThrow().y()+" "+frame.wheels().stream().map(w->w.contactY()).toList());
            for(var wheel:frame.wheels()) if(wheel.driven()!=(i==0 || wheel.wheelIndex()>=2)
                    || wheel.driven()!=(wheel.slipPower()>0)) throw new AssertionError(wheel.toString());
            System.out.println("[LAB] DRIVE burnout passed "+ids[i]);
        }
        return false;
    }
    static boolean hud(Minecraft mc,int t) {
        var cfg=AerobaticsClient.settings();
        if(t==0) {
            cfg.groundEnabled=cfg.racingHud=true;
            cfg.counterAssist=cfg.roadEsc=cfg.roadTcs=cfg.roadAbs=true;
            cfg.groundDrift=.85;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65:mustang_65");
        }
        if(t<60) return false;
        var keys=AerobaticsClient.groundBindings();
        keys[0].setDown(t<210);
        keys[3].setDown(t>=171 && t<190);
        keys[4].setDown(t>=171 && t<177);
        keys[1].setDown(t>=211 && t<232);
        if(t==200 && !GroundProvider.telemetry().wheelFrame() && dev.mcoo.aerobatics.AerobaticsClient.serverEditor()
                && (dev.mcoo.aerobatics.integration.GroundProvider.interventions()&3)!=0) throw new AssertionError("missing wheel data");
        if(t==220) cfg.roadEsc=cfg.counterAssist=false;
        if(t==235) cfg.roadAbs=cfg.roadTcs=false;
        if(t==69 || t==150 || t==190 || t==200 || t==225 || t==240 || t==340) {
            var s=FlyMeApi.currentGroundStatus().orElseThrow();
            System.out.println("[LAB] HUD "+t+" speed="+s.speedKmh()+" slip="+s.driftAngleDeg()+" rpm="+dev.mcoo.aerobatics.integration.GroundProvider.rpm()+" flags="+dev.mcoo.aerobatics.integration.GroundProvider.interventions());
            Probe.shot(mc);
        }
        if(t==332) cfg.racingHud=false;
        if (t == 345) {
            if (!AerobaticsClient.driving() || dev.mcoo.aerobatics.integration.GroundProvider.redline() <= 0)
                throw new AssertionError("missing driving telemetry before release");
            cfg.groundEnabled = false;
            AerobaticsClient.changed();
        }
        if (t < 355) return false;
        var idle = dev.mcoo.aerobatics.integration.GroundProvider.telemetry();
        if (idle.gear() != 0 || idle.rpm() != 0 || idle.redline() != 0 || idle.interventions() != 0)
            throw new AssertionError("stale telemetry after release: " + idle);
        System.out.println("[LAB] released driving telemetry: " + idle);
        return true;
    }
    static boolean counter(Minecraft mc, int t) {
        if (t == 0) mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65_race:mustang_65_race");
        if (t < 60) return false;
        if (AerobaticsClient.driving()) throw new AssertionError("expected native controls");
        KeyMapping.get("key.flymetothemcoo.pitch_down").setDown(true);
        KeyMapping.get("key.flymetothemcoo.steer_right").setDown(t >= 115 && t < 130);
        KeyMapping.get("key.flymetothemcoo.steer_left").setDown(t >= 130 && t < 146);
        float yaw = FlyMeApi.currentVehicleAttitude().orElseThrow().yaw();
        if (t == 115 || t == 130 || t == 146 || t == 175) {
            System.out.println("[LAB] native turn " + t + " yaw=" + yaw);
            if (t == 130 && Mth.wrapDegrees(yaw - previous) < 10) throw new AssertionError("right");
            if (t == 146 && Mth.wrapDegrees(yaw - previous) > -5) throw new AssertionError("left");
            previous = yaw;
        }
        if (t < 190) return false;
        if (Math.abs(Mth.wrapDegrees(yaw - previous)) > .1) throw new AssertionError("residual yaw");
        return true;
    }
    private static double small, hand;
    static boolean mustang(Minecraft mc, int t) {
        if (t == 0) {
            AerobaticsClient.settings().groundEnabled = true;
            AerobaticsClient.settings().counterAssist = false;
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65_race:mustang_65_race");
        }
        if (t < 65) return false;
        if (!AerobaticsClient.driving()) throw new AssertionError("not driving");
        var keys = AerobaticsClient.groundBindings();
        keys[0].setDown(true);
        keys[3].setDown(t >= 117 && t < 145 && t % 4 == 1 || t >= 175);
        keys[4].setDown(t >= 175 && t < 181);
        double slip = Math.abs(FlyMeApi.currentGroundStatus().orElseThrow().driftAngleDeg());
        if (t >= 117 && t < 160) small = Math.max(small, slip);
        if (t >= 175) hand = Math.max(hand, slip);
        if (t < 205) return false;
        System.out.println("[LAB] Mustang peak slip taps="+small+" hand="+hand);
        if (hand < 10) throw new AssertionError("handbrake entry");
        return true;
    }
    static boolean weather(Minecraft mc, int t) throws Exception {
        var commands = mc.player.connection;
        if (t == 0) {
            AerobaticsClient.settings().groundEnabled = true;
            commands.sendCommand("weather clear");
            commands.sendCommand("fill ~-6 ~-1 ~-6 ~6 ~-1 ~6 minecraft:stone");
            commands.sendCommand("flymetothemcoo proxy def aerobatics:car");
        }
        if (t == 50) commands.sendCommand("weather rain 300s");
        if (t == 180) commands.sendCommand("fill ~-6 ~5 ~-6 ~6 ~5 ~6 minecraft:stone");
        if (t == 205) {
            commands.sendCommand("fill ~-6 ~5 ~-6 ~6 ~5 ~6 minecraft:air");
        }
        if (t == 45 || t == 175 || t == 200 || t == 230) {
            var server = mc.getSingleplayerServer();
            server.submit(() -> {
                try {
                    var registry = Class.forName("dev.flymetothemcoo.adapter262.server.VehicleRuntimeRegistry");
                    var field = registry.getDeclaredField("RUNTIMES");
                    field.setAccessible(true);
                    var car = ((java.util.Map<?,?>)field.get(null)).values().iterator().next();
                    var sample = car.getClass().getDeclaredField("lastGroundSample");
                    sample.setAccessible(true);
                    var s = sample.get(car);
                    float grip = (float)s.getClass().getMethod("frontGrip").invoke(s);
                    float rear = (float)s.getClass().getMethod("rearGrip").invoke(s);
                    float rain = server.overworld().getRainLevel(1);
                    System.out.println("[LAB] weather tick="+t+" rain="+rain+" grip="+grip+"/"+rear);
                    float expected = t == 175 || t == 230 ? .75f : 1f;
                    if (t > 45 && rain < .99 || Math.abs(grip-expected)>.01 || Math.abs(rear-expected)>.01)
                        throw new AssertionError("weather grip at "+t);
                } catch (ReflectiveOperationException e) { throw new RuntimeException(e); }
            }).join();
        }
        return t > 235;
    }
    private static double turn, camera, lastCamera, maxCameraStep;
    private static float previous;
    private static int sliding;
    private static net.minecraft.world.phys.Vec3 origin;

    static boolean camera(Minecraft mc, int t) throws Exception {
        var cfg = AerobaticsClient.settings();
        if (t == 0) {
            cfg.groundEnabled = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("flymetothemcoo proxy def ford_mustang_65_race:mustang_65_race");
        }
        if (t == 65 || t == 85 || t == 105) {
            var cam = mc.gameRenderer.mainCamera();
            var pos = cam.position();
            var left = new net.minecraft.world.phys.Vec3(cam.leftVector());
            var center = mc.player.getVehicle().getBoundingBox().getCenter();
            double seat = mc.player.position().subtract(center).dot(left);
            double side = pos.subtract(center).dot(left);
            System.out.println("[LAB] camera tick="+t+" seat="+seat+" side="+side+" pitchY="+cam.forwardVector().y());
            if (t == 85) {
                var delta = pos.subtract(origin);
                double up = delta.dot(new net.minecraft.world.phys.Vec3(cam.upVector()));
                double back = -delta.dot(new net.minecraft.world.phys.Vec3(cam.forwardVector()));
                if (Math.abs(side+1)>.03 || Math.abs(up-.5)>.03 || Math.abs(back-2)>.03) throw new AssertionError("offset "+delta);
                cfg.groundRight = cfg.groundUp = cfg.groundDistance = 0;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            } else {
                if (Math.abs(seat)<.4 || Math.abs(side)>.03 || cam.forwardVector().y()>-.15) throw new AssertionError("framing");
                origin = pos;
                Probe.shot(mc);
                cfg.groundRight = 1; cfg.groundUp = .5; cfg.groundDistance = 2;
            }
        }
        if (t == 110) mc.player.setYRot(100);
        if (t == 115) mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        if (t == 135 || t == 190) mc.gui.setScreen(null);
        if (t == 149) mc.gui.setScreen(new net.minecraft.client.gui.screens.PauseScreen(true));
        if (t == 130 || t == 145 || t == 185 || t == 201) {
            var cam = mc.gameRenderer.mainCamera();
            var delta = cam.position().subtract(mc.player.getVehicle().getBoundingBox().getCenter());
            double side = delta.dot(new net.minecraft.world.phys.Vec3(cam.leftVector()));
            if (Math.abs(side+1)>.04 || cam.forwardVector().z() > -.95)
                throw new AssertionError("menu camera "+t+" side="+side+" f="+cam.forwardVector());
            System.out.println("[LAB] menu camera " + t + " side=" + side);
        }
        return t >= 205;
    }

    static boolean step(Minecraft mc, int t) throws Exception {
        if (t == 0) {
            if (Boolean.getBoolean("lab.ice")) mc.player.connection.sendCommand("fill ~-22 ~-1 ~-22 ~22 ~-1 ~22 minecraft:blue_ice");
            AerobaticsScreen.open();
        }
        if (t == 6 || t == 21) {
            HubCheck.nav(mc.gui.screen(), t == 6 ? "road" : "flight");
        }
        if (t == 15) Probe.shot(mc);
        if (t == 28) {
            mc.gui.setScreen(null);
            AerobaticsClient.settings().groundEnabled = true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:car");
        }
        if (t < 80) return false;
        if (!AerobaticsClient.driving()) throw new AssertionError("ground provider");
        if (t == 80 || t == 100) {
            KeyMapping.set(InputConstants.Type.KEYSYM.getOrCreate(32), t == 80);
            if (mc.options.keyJump.isDown() || !AerobaticsClient.groundBindings()[4].isDown() && t == 80)
                throw new AssertionError("handbrake priority");
        }
        var keys = AerobaticsClient.groundBindings();
        keys[0].setDown(t < 460);
        keys[3].setDown(t >= 150 && t < 425);
        keys[2].setDown(t >= 425 && t < 433);
        keys[4].setDown(t < 100 || t >= 210 && t < 216);
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        var status = FlyMeApi.currentGroundStatus().orElseThrow();
        if (Boolean.getBoolean("lab.ice") && t == 120) {
            System.out.println("[LAB] ice speed=" + status.forwardSpeedMps());
            if (status.forwardSpeedMps() >= 12 || status.forwardSpeedMps() <= 0) throw new AssertionError("ice traction");
            return true;
        }
        if (t == 98 && status.launchCharge() <= 0) throw new AssertionError("burnout");
        if (t >= 200) {
            var v = mc.gameRenderer.mainCamera().forwardVector();
            double camOffset = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-v.x(), v.z())) - pose.yaw());
            if (t > 200) maxCameraStep = Math.max(maxCameraStep, Math.abs(camOffset - lastCamera));
            lastCamera = camOffset;
            if (t >= 240 && t < 425) {
                turn += Mth.wrapDegrees(pose.yaw() - previous);
                if (status.drifting() && !status.handbraking()) sliding++;
                camera = Math.max(camera, Math.abs(camOffset));
            }
        }
        previous = pose.yaw();
        if (t % 40 == 0 || t == 430) System.out.println("[LAB] "+t+" slip="+status.driftAngleDeg()+" speed="+status.forwardSpeedMps());
        if (t < 480) return false;
        System.out.println("[LAB] circle="+turn+" sliding="+sliding+" camera="+camera+" maxStep="+maxCameraStep+" endCam="+lastCamera);
        if (turn < 360 || sliding < 100 || camera < 4 || maxCameraStep > 4.5 || Math.abs(lastCamera) > 1 || Math.abs(status.driftAngleDeg()) > 4)
            throw new AssertionError("circle/recovery/smoothness");
        return true;
    }

    private static float shortTop;

    static boolean tuning(Minecraft mc, int t) throws Exception {
        var cfg = AerobaticsClient.settings();
        if (t == 0) {
            cfg.groundEnabled = true;
            cfg.groundGear = -0.35; cfg.groundDrift = 0.85; cfg.groundBrake = 0.65;
            cfg.groundSuspension = 0.35; cfg.groundSteering = 0.55;
            AerobaticsScreen.open();
        }
        if (t == 6) {
            HubCheck.nav(mc.gui.screen(), "road");
        }
        if (t==7 || t==9) Probe.shot(mc);
        if (t==8 || t==10) {
            HubCheck.nav(mc.gui.screen(), t == 8 ? "aids" : "input");
        }
        if (t == 12 || t == 19) {
            var brakeKeys = AerobaticsClient.controls().ground;
            var buttons = HubCheck.widgets(mc.gui.screen(),dev.hiore.components.OreButton.class);
            GarageCheck.click(buttons.getLast(), .5f);
            if (!brakeKeys.footbrake.matches(InputConstants.Type.KEYSYM.getOrCreate(t == 12 ? 32 : 340))
                    || !brakeKeys.handbrake.matches(InputConstants.Type.KEYSYM.getOrCreate(t == 12 ? 340 : 32)))
                throw new AssertionError("brake swap");
            System.out.println("[LAB] swapped brakes: " + brakeKeys.footbrake.getTranslatedKeyMessage().getString());
            HubCheck.nav(mc.gui.screen(),"camera");
            if (HubCheck.widgets(mc.gui.screen(),dev.hiore.components.OreSlider.class).size()!=3)
                throw new AssertionError("missing camera section");
            HubCheck.nav(mc.gui.screen(),"aids");
            var sliders = HubCheck.widgets(mc.gui.screen(),dev.hiore.components.OreSlider.class);
            if(sliders.size()!=1) throw new AssertionError("steering curve");
            var slider=sliders.getFirst();
            var bounds=slider.bounds();
            float x=bounds.x()+bounds.width()*(t==12?.25f:.925f), y=bounds.y()+bounds.height()*.5f;
            if(!slider.pointerDown(x,y)) throw new AssertionError("slider disabled");
            slider.pointerUp(x,y);
            HubCheck.nav(mc.gui.screen(),"input");
            if(cfg.groundGear!=-.35 || cfg.groundDrift!=.85) throw new AssertionError("driver settings changed tune");
        }
        if (t == 15) Probe.shot(mc);
        if (t == 22) {
            mc.gui.setScreen(null);
            cfg.groundGear = -1.0; cfg.groundDrift = 0; cfg.groundBrake = 0;
            cfg.groundSuspension = 0; cfg.groundSteering = 0;
            mc.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:car");
        }
        if (t < 60) return false;
        var keys = AerobaticsClient.groundBindings();
        keys[0].setDown(t < 310);
        if (t == 175) {
            shortTop = FlyMeApi.currentGroundStatus().orElseThrow().forwardSpeedMps();
            System.out.println("[LAB] shortGear top=" + shortTop);
            if (shortTop < 12f) throw new AssertionError("short gear did not reach speed: " + shortTop);
            cfg.groundGear = 1.0;
        }
        if (t == 305) {
            float tallTop = FlyMeApi.currentGroundStatus().orElseThrow().forwardSpeedMps();
            System.out.println("[LAB] tallGear top=" + tallTop);
            if (tallTop < shortTop * 1.18f) throw new AssertionError("tall gear did not raise top speed: " + shortTop + " -> " + tallTop);
        }
        return t >= 315;
    }
}

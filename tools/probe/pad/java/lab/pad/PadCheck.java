package lab.pad;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.VehicleAttitude;
import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.InputMode;
import dev.isxander.controlify.api.action.*;
import dev.isxander.controlify.api.controller.Controller;
import dev.isxander.controlify.api.controller.input.InputComponent;
import dev.isxander.controlify.api.ingame.look.*;
import dev.isxander.controlify.api.input.LogicalInput;
import dev.isxander.controlify.impl.Controlify;
import dev.isxander.controlify.impl.action.*;
import dev.isxander.controlify.impl.action.proxy.ActionProxyManagerImpl;
import dev.isxander.controlify.impl.controllermanager.ControllerType;
import dev.isxander.controlify.impl.ingame.look.LookRegistryImpl;
import dev.isxander.controlify.impl.input.signal.LogicalSignal;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.control.FlightController.Input;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import java.lang.reflect.Proxy;
import java.util.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** Hardware-free test fixture for the isolated game. The real action registry, resources,
 * dispatcher, action accessors, add-on provider and integrated flight server are exercised.
 * No system controller is created. Only the device interfaces return scripted data. */
public final class PadCheck {
    private static final String[] NAMES = {"down","up","left","right","increase","decrease","yaw_left","yaw_right"};
    private static final String[] AXES = {"left_stick_up","left_stick_down","left_stick_left","left_stick_right",
            "right_trigger","left_trigger","right_stick_left","right_stick_right",
            "right_stick_up","right_stick_down"};
    private static final String[] LOWER = {"walk_forward","walk_backward","strafe_left","strafe_right",
            "attack","use","look_left","look_right"};
    private static final float[] values = new float[AXES.length];
    private static final Map<Identifier,ActionImpl> actions = new HashMap<>();
    private static final ActionDispatcher dispatch = new ActionDispatcher();
    private static final Input IDLE = new Input(0,0,0,0,false);
    private static final String PREFIX = "mcoo_like_jagger:";
    private static final String AUTO = "controlify_modded:key.mcoo_like_jagger.";
    private static ControlifyApi simulated;
    private static Controller controller;
    private static InputMode mode = InputMode.CONTROLLER;
    private static boolean connected = true;
    private static int requested = -1, started = -1;
    private static double y0, yaw0;
    private static boolean oldEnabled, oldAssist;
    private static VehicleAttitude before;

    public static ControlifyApi source(ControlifyApi actual) {
        return simulated == null ? actual : simulated;
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new AssertionError("[PAD] " + reason);
    }

    private static ActionImpl action(String id) {
        return Objects.requireNonNull(actions.get(Identifier.parse(id)), "Missing action " + id);
    }

    private static LogicalInput input(String path) {
        return new LogicalInput.Single(Identifier.parse("controlify:" + path));
    }

    private static void begin(Minecraft mc, String craft) {
        check(Boolean.getBoolean("lab.pad.noHardware"), "SDL isolation not confirmed");
        var cf = Controlify.instance();
        var defaults = cf.defaultBindManager().getDefaultBindProvider(ControllerType.DEFAULT.id());
        for (var spec : ActionSpecRegistryImpl.INSTANCE.getActionSpecs()) {
            String key = spec.id().toString();
            if (!(key.startsWith(PREFIX) || key.startsWith(AUTO) || key.startsWith("controlify:"))) continue;
            var bindings = defaults.getDefaultBindings(spec.id());
            var current = bindings;
            if (key.equals(AUTO+"toggle") || key.equals(AUTO+"settings")) {
                // These two keys intentionally have no defaults. Bind them in memory for this run.
                current = List.of(ActionBinding.of(input(key.equals(AUTO+"toggle") ? "button/lab_toggle" : "button/lab_settings")));
            } else if (key.equals(PREFIX + "strafe_right")) {
                check(bindings.isEmpty(), "strafe should be unbound by default");
                current = List.of(ActionBinding.of(input("axis/lab_strafe")));
            }
            var a = new ActionImpl(spec, current, bindings, cf.activatorConfigManager().getConfig(spec.id()), dispatch);
            a.reset();
            dispatch.addAction(a);
            actions.put(spec.id(),a);
        }
        for (int i = 0; i < 8; i++) {
            var a = action(PREFIX + NAMES[i]);
            check(a.boundInputs().contains(input("axis/" + AXES[i])), "wrong default for " + a.spec().id());
            if (i < 6) check(!actions.containsKey(Identifier.parse(AUTO + NAMES[i])), "duplicate axis proxy");
        }
        check(!actions.containsKey(Identifier.parse(AUTO + "strafe_left"))
                && !actions.containsKey(Identifier.parse(AUTO + "strafe_right")), "duplicate strafe proxy");
        InputComponent component = new InputComponent() {
            public Action getAction(Identifier id) { return actions.get(id); }
            public boolean isGamepad() { return true; }
        };
        controller = (Controller) Proxy.newProxyInstance(Controller.class.getClassLoader(),
                new Class<?>[]{Controller.class}, (proxy,method,args) -> switch (method.getName()) {
                    case "input" -> component;
                    case "uid", "name", "driverReportedName", "toString" -> "sandbox-pad";
                    case "typeId" -> ControllerType.DEFAULT.id();
                    case "gyro", "dualsense" -> Optional.empty();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        simulated = (ControlifyApi) Proxy.newProxyInstance(ControlifyApi.class.getClassLoader(),
                new Class<?>[]{ControlifyApi.class}, (proxy,method,args) -> switch (method.getName()) {
                    case "currentInputMode" -> mode;
                    case "getCurrentController" -> connected ? Optional.of(controller) : Optional.empty();
                    default -> throw new UnsupportedOperationException(method.getName());
                });
        var cfg = AerobaticsClient.settings();
        oldEnabled = cfg.enabled;
        oldAssist = cfg.assist;
        cfg.enabled = cfg.assist = false;
        AerobaticsClient.changed();
        contexts(mc);
        routing(false, false);
        System.out.println("[PAD] registry loaded, eight default axes, no duplicate key proxies");
        mc.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:" + craft);
    }

    private static void contexts(Minecraft mc) {
        dispatch.setCurrentContexts(ActionLayerRegistryImpl.INSTANCE.getActiveContexts(mc));
        dispatch.accept(new LogicalSignal.Frame(System.nanoTime(), 50_000_000L));
    }

    private static void routing(boolean active, boolean looking) {
        for (int i = 0; i < NAMES.length; i++) {
            var stick = input("axis/" + AXES[i]);
            boolean owned = active && !(looking && i >= 6);
            check(dispatch.reaches(stick, action(PREFIX + NAMES[i])) == owned, "overlay " + NAMES[i]);
            check(dispatch.reaches(stick, action("controlify:" + LOWER[i])) != owned, "lower " + LOWER[i]);
        }
    }

    private static void axis(int n, float value) {
        dispatch.accept(new LogicalSignal.AxisMoved(System.nanoTime(), input("axis/" + AXES[n]), value, value - values[n]));
        values[n] = value;
    }

    private static void hotkey(int index) {
        var key = AerobaticsClient.bindings()[index];
        var a = action(AUTO + (index == 6 ? "toggle" : "settings"));
        check(ActionProxyManagerImpl.INSTANCE.isKeyMappingProxy(a.spec().id()), "proxy registration");
        var button = a.bindings().getFirst().input();
        dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), button));
        check(a.pulse().consumePulse(), "proxy pulse " + key.getName());
        // The native coordinator is intentionally absent. Deliver the real action pulse
        // via Controlify's own per-key click bridge, without touching operating system input.
        ((KeyMappingHandle)(Object)key).controlify$click();
        dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), button));
        System.out.println("[PAD] registered proxy + pulse + per-key bridge " + key.getName());
    }

    private static void analog() {
        for (int i = 0; i < 8; i++) {
            axis(i, .625f);
            var f = PadInput.read(IDLE, 2, .15);
            double value = switch (i) {
                case 0, 1 -> f.pitch();
                case 2, 3 -> f.roll();
                case 4, 5 -> f.throttle();
                default -> f.mouseDx() * .15 / 2;
            };
            double expected = (i == 0 || i == 3 || i == 4 || i == 7) ? .625 : -.625;
            check(Math.abs(value - expected) < 1e-5, NAMES[i] + " expected " + expected + " got " + value);
            axis(i, 0);
        }
        axis(0, .5f);
        mode = InputMode.KEYBOARD_MOUSE;
        check(PadInput.read(IDLE,2,.15).pitch() == 0, "keyboard mode");
        mode = InputMode.MIXED;
        check(PadInput.read(IDLE,2,.15).pitch() == .5f, "mixed mode");
        check(PadInput.read(new Input(0,-1,0,0,false),2,.15).pitch() == -1, "manual key priority");
        connected = false;
        check(PadInput.read(IDLE,2,.15).pitch() == 0, "disconnect");
        connected = true;
        mode = InputMode.CONTROLLER;
        axis(0, 0);
        axis(0, .5f);
        axis(4, .5f);
        var soft = PadInput.read(IDLE, 2, .15, 1);
        var fast = PadInput.read(IDLE, 2, .15, -1);
        check(soft.pitch() == .125f && fast.pitch() == .75f && soft.throttle() == .5f && fast.throttle() == .5f,
                "stick curve shapes live analog input and leaves triggers proportional");
        axis(0, 0);
        axis(4, 0);
        System.out.println("[PAD] stick curve changes half deflection to 0.125 or 0.75; trigger stays at 0.5");
        var strafe = input("axis/lab_strafe");
        dispatch.accept(new LogicalSignal.AxisMoved(System.nanoTime(), strafe, .625f, .625f));
        check(PadInput.read(IDLE, 2, .15).lateral() == .625f, "analog strafe");
        dispatch.accept(new LogicalSignal.AxisMoved(System.nanoTime(), strafe, 0, -.625f));
        check(PadInput.read(IDLE, 2, .15).lateral() == 0f, "strafe release");
        System.out.println("[PAD] eight signed analog half axes passed at 0.625; mixed, keyboard and disconnect passed");
    }

    private static void look(Minecraft mc, boolean suppress) {
        try {
            var field = LookRegistryImpl.class.getDeclaredField("scalers");
            field.setAccessible(true);
            var factories = (Map<?,?>)field.get(LookRegistryImpl.INSTANCE);
            var factory = (LookScalerFactory)factories.get(Identifier.parse(PREFIX + "flight"));
            check(factory != null, "look scaler missing");
            double[] result = {1,1,1,1};
            factory.create(controller).scale(new LookContext(controller, mc.player, .05, 0, 0), new LookScales() {
                public void rate(double x, double y) { result[0] *= x; result[1] *= y; }
                public void direct(double x, double y) { result[2] *= x; result[3] *= y; }
            });
            for (double r : result) check(r == (suppress ? 0 : 1), "look scaler state");
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    public static boolean step(Minecraft mc, int t) {
        if (t == 0) begin(mc, "helicopter");
        contexts(mc);
        var vehicle = FlyMeApi.currentVehicleAttitude().orElse(null);
        if (requested < 0) {
            check(t < 240, "vehicle timeout");
            if (vehicle == null || !vehicle.localPlayerPiloting()) return false;
            hotkey(6);
            requested = t;
            return false;
        }
        if (started < 0) {
            check(t < requested + 100, "takeover timeout " + AerobaticsClient.status());
            if (!AerobaticsClient.flying()) return false;
            started = t;
        }
        int elapsed = t - started;
        if (elapsed == 0) {
            routing(true, false);
            look(mc,true);
            analog();
            y0 = vehicle.y();
            yaw0 = vehicle.yaw();
            axis(4,1);
        }
        if (elapsed == 42) { axis(0,.5f); axis(3,.5f); }
        if (elapsed == 50) { axis(0,0); axis(3,0); axis(7,.75f); }
        if (elapsed == 62) { axis(7,0); axis(4,0); }
        if (elapsed == 76) {
            var free = KeyMapping.get("key.flymetothemcoo.free_look");
            free.setDown(true);
            contexts(mc);
            routing(true,true);
            look(mc,false);
            free.setDown(false);
            contexts(mc);
            routing(true,false);
            look(mc,true);
            System.out.println("[PAD] Free Look preserved roll/throttle, released heading and both look scales");
        }
        if (elapsed == 90) {
            double dy = vehicle.y() - y0;
            double yaw = Math.IEEEremainder(vehicle.yaw() - yaw0,360);
            System.out.println("[PAD] integrated server dy=" + dy + " pitch=" + vehicle.pitch()
                    + " roll=" + vehicle.roll() + " yawDelta=" + yaw);
            check(dy > 1 && !vehicle.onGround() && vehicle.pitch() > 2 && vehicle.roll() > 2 && yaw > 4,
                    "in-game motion");
            hotkey(7);
        }
        if (elapsed == 96) {
            check(mc.gui.screen() instanceof AerobaticsScreen && !AerobaticsClient.flying(), "settings and release");
            net.minecraft.client.Screenshot.grab(mc, false);
            look(mc,false);
            mc.gui.setScreen(null);
            mc.mouseHandler.grabMouse();
        }
        if (elapsed == 108) {
            check(AerobaticsClient.flying(), "reacquire after GUI");
            hotkey(6);
        }
        if (elapsed >= 115) {
            check(!AerobaticsClient.settings().enabled && !AerobaticsClient.flying(), "toggle release");
            routing(false,false);
            look(mc,false);
            simulated = null;
            AerobaticsClient.settings().enabled = oldEnabled;
            AerobaticsClient.settings().assist = oldAssist;
            AerobaticsClient.changed();
            System.out.println("[PAD] PASS Controlify dispatcher, flight, Free Look, GUI and release; no hardware");
            return true;
        }
        return false;
    }

    private static boolean reaches(String path, String name) {
        return dispatch.reaches(input(path), action(PREFIX + name));
    }

    private static void shoulder(String side, boolean pressed) {
        var button = input("button/" + side + "_shoulder");
        if (pressed) dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), button));
        else dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), button));
    }

    private static double dynamicDistance;
    public static boolean road(Minecraft mc, int t) {
        if (t == 0) {
            AerobaticsClient.settings().groundEnabled = true;
            begin(mc,"car");
        }
        contexts(mc);
        if (t == 20 || t == 35) {
            mc.options.setCameraType(t == 20 ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            axis(7,.55f); axis(8,.35f);
        }
        if (t == 22 || t == 37) {
            check(reaches("button/right_shoulder", "road_rear"), "RB mapping");
            shoulder("right", true);
        }
        if (t == 25 || t == 40) {
            var v = mc.gameRenderer.mainCamera().forwardVector();
            double yaw = Math.toDegrees(Math.atan2(-v.x(), v.z())) - FlyMeApi.currentVehicleAttitude().orElseThrow().yaw();
            check(Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - 180)) < 1, "rear view " + yaw);
            System.out.println("[LAB] rear yaw=" + yaw);
            shoulder("right", false);
        }
        if (t == 27 || t == 42 || t == 33 || t == 48) {
            var v = mc.gameRenderer.mainCamera().forwardVector();
            double angle = net.minecraft.util.Mth.wrapDegrees(Math.toDegrees(Math.atan2(-v.x(),v.z())) - FlyMeApi.currentVehicleAttitude().orElseThrow().yaw());
            System.out.println("[LAB] view " + t + " yaw=" + angle + " y=" + v.y());
            if (t == 27 || t == 42) {
                check(Math.abs(angle - 77.6) < 1 && Math.abs(v.y() - (t == 27 ? .365 : .198)) < .02,"right stick view");
                axis(7,0); axis(8,0);
            } else check(Math.abs(angle) < 1 && Math.abs(v.y() + (t == 33 ? 0 : .174)) < .02,"center view");
        }
        if (t < 50) return false;
        if (t == 50) {
            check(AerobaticsClient.driving() && reaches("axis/right_trigger","road_drive")
                    && reaches("axis/left_trigger","road_reverse") && reaches("button/south","road_handbrake")
                    && reaches("axis/left_stick_left","road_steer_left") && reaches("axis/left_stick_right","road_steer_right")
                    && !dispatch.reaches(input("button/south"),action("controlify:jump")),"road overlay");
            axis(4,1);
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), input("button/south")));
        }
        if (t == 78) {
            check(FlyMeApi.currentGroundStatus().orElseThrow().launchCharge() > .25,"A + RT burnout");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), input("button/south")));
            axis(3,.65f);
        }
        if (t == 118) {
            var s = FlyMeApi.currentGroundStatus().orElseThrow();
            check(s.forwardSpeedMps() > 3 && s.wheelSteerDeg() < -10,"launch and turn");
            axis(3,0); axis(4,0); axis(5,1);
        }
        if (t == 220) {
            check(FlyMeApi.currentGroundStatus().orElseThrow().forwardSpeedMps() < -1,"LT reverse");
            axis(5,0); axis(4,1);
        }
        if (t == 326) axis(3,.25f);
        if (t == 341) {
            var s = FlyMeApi.currentGroundStatus().orElseThrow();
            check(s.wheelSteerDeg() < -2 && !s.drifting(), "high speed correction");
            axis(3,.05f);
        }
        if (t == 356) yaw0 = FlyMeApi.currentVehicleAttitude().orElseThrow().yaw();
        if (t == 369) {
            var s = FlyMeApi.currentGroundStatus().orElseThrow();
            double delta = FlyMeApi.currentVehicleAttitude().orElseThrow().yaw() - yaw0;
            System.out.println("[LAB] centered wheel=" + s.wheelSteerDeg() + " yaw change=" + delta);
            check(Math.abs(delta)<.05 && Math.abs(s.wheelSteerDeg())<.01, "steering recenter");
            axis(3,0);
        }
        if(t==510 || t==554) {
            var camera=mc.gameRenderer.mainCamera();
            var delta=camera.position().subtract(mc.player.getVehicle().getBoundingBox().getCenter());
            double distance=-delta.dot(new net.minecraft.world.phys.Vec3(camera.forwardVector()));
            if(t==510) {
                dynamicDistance=distance;
                AerobaticsClient.settings().dynamicCamera=false;
            } else {
                System.out.println("[LAB] dynamic distance="+dynamicDistance+" fixed="+distance);
                check(dynamicDistance-distance>.55 && dynamicDistance-distance<1.3,"dynamic camera pullback");
                AerobaticsClient.settings().dynamicCamera=true;
            }
        }
        if (t == 370 || t == 382 || t == 534 || t == 560 || t == 590) {
            var state = FlyMeApi.currentGroundStatus().orElseThrow();
            float speed = state.forwardSpeedMps();
            System.out.println("[LAB] cruise tick=" + t + " speed=" + speed + " brake=" + state.braking());
            if (t == 370) {
                check(speed > 27, "full throttle");
                axis(4,.5f);
            } else if (t == 382) check(speed > 24 && speed < 28 && !state.braking(), "gradual coast");
            else if (t == 590) check(speed < 17, "released throttle");
            else check(Math.abs(speed - 17.5) < .1, "half throttle cruise");
            if (t == 560) axis(4,0);
        }
        if (t == 590) { axis(4,1); axis(5,.25f); }
        if (t == 618 || t == 650) {
            var state = FlyMeApi.currentGroundStatus().orElseThrow();
            float gas = FlyMeApi.currentVehicleStatus().orElseThrow().engineTarget();
            System.out.println("[LAB] overlap gas="+gas+" speed="+state.forwardSpeedMps()+" braking="+state.braking());
            check(gas > .95 && state.braking(), "independent brake");
            if (t == 618) { check(state.forwardSpeedMps()>16,"light braking keeps drive"); axis(5,1); }
            else check(state.forwardSpeedMps()<8,"full brake");
        }
        if (t==650) {
            axis(4,0); axis(5,0);
            check(reaches("button/east","road_shift_up") && reaches("button/west","road_shift_down"),"manual paddle mappings");
            AerobaticsClient.settings().manualGears=true;
        }
        if(t==665) {
            int gear=dev.mcoo.aerobatics.integration.GroundProvider.gear();
            System.out.println("[LAB] AT to MT after braking gear="+gear);
            check(gear==1,"select low gear after braking");
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(),input("button/east")));
        }
        if(t==676) {
            check(dev.mcoo.aerobatics.integration.GroundProvider.gear()==2,"one upshift while held");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(),input("button/east")));
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(),input("button/west")));
        }
        if(t==685) {
            check(dev.mcoo.aerobatics.integration.GroundProvider.gear()==1,"downshift");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(),input("button/west")));
            System.out.println("[LAB] B/X manual shift 1-2-1 passed");
        }
        if (t < 685) return false;
        System.out.println("[LAB] ROAD PAD PASS");
        return true;
    }

    public static boolean heliStep(Minecraft mc, int t) {
        if(t==0) {
            begin(mc,"helicopter");
            AerobaticsClient.settings().heliEnabled=true;
        }
        contexts(mc);
        if(t<45) return false;
        var pose=FlyMeApi.currentVehicleAttitude().orElseThrow();
        var r=FlyMeApi.currentRotorStatus().orElseThrow();
        if(t%5==0) System.out.println("[LAB] rotor "+t+" y="+pose.y()+" col="+r.collective()+" A="+action(PREFIX+"heli_hover").continuous().getContinuous()+" angle="+pose.roll());
        if(t==45) {
            check(reaches("axis/right_trigger","heli_raise") && reaches("button/south","heli_hover")
                    && reaches("axis/right_stick_right","heli_view_r") && reaches("button/west","heli_level"),"heli bindings");
            axis(4,1);
        }
        if(t==85) axis(4,0);
        if(t==120) {
            check(!pose.onGround() && r.collective()>.98f,"RT launch");
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(),input("button/south")));
        }
        if(t==124) dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(),input("button/south")));
        if(t==165) {
            check(Math.abs(r.collective()-.75)<.035,"A hover");
            before=pose;
            shoulder("right",true);
        }
        if(t==180) {
            shoulder("right",false);
            check(Math.IEEEremainder(pose.yaw()-before.yaw(),360)>6,"right pedal");
            axis(3,.55f); axis(0,.5f);
        }
        if(t==196) {
            axis(3,0); axis(0,0);
            System.out.println("[LAB] pad pitch="+pose.pitch()+" roll="+pose.roll()+" collective="+r.collective());
            check(pose.pitch()>2 && pose.roll()>2,"cyclic");
            lab.Probe.shot(mc);
        }
        return t>207;
    }

    private static void checkView(Minecraft mc, double expected, boolean up) {
        var v = mc.gameRenderer.mainCamera().forwardVector();
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        double yaw = Math.IEEEremainder(Math.toDegrees(Math.atan2(-v.x(),v.z()))-pose.yaw(),360);
        System.out.println("[LAB] view yaw="+yaw+" y="+v.y()+" expected="+expected);
        check(Math.abs(Math.IEEEremainder(yaw-expected,360))<3 && (!up || v.y()>.2), "flight camera");
    }

    public static boolean plane(Minecraft mc, int t) {
        if (t==0) {
            begin(mc,"airplane");
            AerobaticsClient.settings().enabled = true;
            AerobaticsClient.changed();
        }
        contexts(mc);
        if (t<36) return false;
        check(AerobaticsClient.flying(),"plane control");
        int k=(t-36)%32;
        if (k==0) {
            mc.options.setCameraType(t==36 ? net.minecraft.client.CameraType.FIRST_PERSON : net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            shoulder("left",true);
            axis(7,.55f); axis(8,.35f);
        }
        if (k==5 || k==15) {
            checkView(mc,77.6,true);
            check(PadInput.current().yaw(0)==0,"look leaked yaw");
            if (k==5) shoulder("right",true);
            else shoulder("left",false);
        }
        if (k==10) { checkView(mc,180,false); shoulder("right",false); }
        if (k==20) {
            checkView(mc,0,false);
            check(PadInput.current().yaw(0)==0,"yaw before centering");
            axis(7,0); axis(8,0);
        }
        if (k==25) {
            axis(7,.6f);
            check(PadInput.current().yaw(0)>.5,"yaw restored");
            axis(7,0);
        }
        return t>=98;
    }

    public static boolean spaceshipStep(Minecraft mc, int t) throws Exception {
        if (t == 0) {
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
            AerobaticsClient.settings().setEnabledFor("SPACESHIP", false);
            begin(mc, "droplet");
        }
        contexts(mc);
        if (!AerobaticsClient.spaceshipPiloting()) {
            check(t < 200, "spaceship never obtained a negotiated pilot seat");
            return false;
        }
        var pose = FlyMeApi.currentVehicleAttitude().orElseThrow();
        if (started < 0) started = t;
        int elapsed = t - started;
        if (elapsed < 335) {
            String input = "";
            String[] codes={"LS-up","LS-down","LS-left","LS-right","RT","LT","RS-left","RS-right","RS-up","RS-down"};
            for(int i=0;i<values.length;i++) if(values[i]!=0) input+=codes[i]+"="+values[i]+" ";
            if (elapsed>240 && elapsed<=255) input+="RB";
            if (elapsed>255 && elapsed<=270) input+="LB";
            if (elapsed>270 && elapsed<=300) input+="B";
            lab.ShipCheck.frame(mc,elapsed,elapsed<=153?"normal":"pad",input.trim());
        }
        if (elapsed == 1) {
            check(!AerobaticsClient.flying(), "ordinary mode");
            check(reaches("axis/left_stick_left", "ship_steer_left")
                    && !reaches("axis/left_stick_left", "ship_strafe_left")
                    && !reaches("axis/right_stick_up", "ship_pitch_down")
                    && !reaches("button/left_shoulder", "ship_roll_left"), "ordinary action routing");
            before = pose;
            axis(4, .625f);
            check(reaches("axis/right_trigger", "ship_climb"), "RT routes to spaceship");
            check(PadInput.current().vertical() == .625f, "normal RT reads from the action");
        }
        if (elapsed == 41) {
            check(FlyMeApi.currentVehicleStatus().orElseThrow().throttle()==0,"vertical lift HUD zero");
            check(pose.pitch() < -2 && pose.pitch() >= -6.1 && pose.y() - before.y() > 2, "normal RT lifts, dy=" + (pose.y() - before.y())
                    + ", input=" + PadInput.current() + ", status=" + FlyMeApi.currentVehicleStatus());
            axis(4, 0);
            before = pose;
            axis(3, .625f);
        }
        if (elapsed == 63) {
            check(Math.IEEEremainder(pose.yaw() - before.yaw(), 360) > 13
                    && Math.hypot(pose.x() - before.x(), pose.z() - before.z()) < .3
                    && pose.roll() > 4 && pose.roll() <= 12.1, "normal yaw banks without translation");
            before = pose;
            axis(3, 0);
            axis(0, .625f);
        }
        if (elapsed == 95) {
            check(forwardSpeed(pose) > 20 && Math.abs(pose.roll()) < .2 && Math.abs(pose.y()-before.y())<.15,
                    "ordinary level flight and bank return");
            axis(0, 0);
            axis(1, .625f);
        }
        if (elapsed == 132) {
            check(forwardSpeed(pose) < -5 && forwardSpeed(pose) > -8, "normal left stick reverse is proportional");
            axis(1, 0);
            before = pose;
            axis(5, .625f);
        }
        // Native flight at low altitude consumes 10 ticks confirming descent.
        // Verify the actual trigger, then allow 11 ticks for motion and replay.
        if (elapsed == 137) check(PadInput.current().vertical() == -.625f, "normal LT action");
        if (elapsed == 153) {
            check(pose.y() < before.y() - .5 && pose.velocityY() < 0, "normal LT descends");
            axis(5, 0);
            AerobaticsClient.setEnabled(true);
            AerobaticsClient.changed();
            System.out.println("[PAD] ordinary spaceship passed triggers and left-stick steering and propulsion");
        }
        if (elapsed == 164) {
            check(AerobaticsClient.flying() && !pose.onGround(), "aerobatics takes over in air");
            check(reaches("axis/left_stick_left", "ship_yaw_left")
                    && reaches("axis/left_stick_right", "ship_yaw_right")
                    && reaches("axis/left_stick_up", "ship_pitch_down")
                    && reaches("axis/left_stick_down", "ship_pitch_up")
                    && reaches("axis/right_stick_left", "star_view_left")
                    && reaches("axis/right_stick_right", "star_view_right")
                    && reaches("axis/right_trigger", "star_thrust") && reaches("axis/left_trigger", "star_brake")
                    && reaches("button/left_shoulder", "ship_roll_left")
                    && reaches("button/right_shoulder", "ship_roll_right")
                    && reaches("button/right_stick", "star_rear")
                    && reaches("button/left_stick", "star_slide_mode")
                    && reaches("button/north", "star_coast")
                    && !reaches("axis/left_stick_left", "ship_steer_left"), "acro action routing");
            before = pose;
            axis(4, 1);
        }
        if (elapsed == 189) {
            check(forwardSpeed(pose)>30, "RT accelerates");
            axis(4,0);
            before=pose;
            axis(7,.55f);
        }
        if (elapsed == 196) {
            checkView(mc, .55*145, false);
            var rear = input("button/right_stick");
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), rear));
        }
        if (elapsed == 204) {
            checkView(mc, 180, false);
            check(PadInput.read(IDLE,2,.15).roll()==0, "R3 must not roll");
            var rear = input("button/right_stick");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), rear));
        }
        if (elapsed == 209) {
            checkView(mc, .55*145, false);
            check(forwardSpeed(pose)>40 && Math.abs(pose.yaw()-before.yaw())<1 && Math.abs(pose.roll())<1,"cruise and look");
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), input("button/left_stick")));
        }
        if (elapsed == 214) {
            checkView(mc, 0, false);
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), input("button/left_stick")));
        }
        if (elapsed == 218) {
            checkView(mc, 0, false);
            axis(7,0);
            before = pose;
            axis(3, .75f);
            axis(1, .35f);
        }
        if (elapsed == 240) {
            System.out.println("[PAD] steering " + before + " -> " + pose);
            check(pose.pitch() < before.pitch() - 4
                    && Math.IEEEremainder(pose.yaw() - before.yaw(), 360) > 4,
                    "left stick changes pitch and yaw");
            axis(3, 0);
            axis(1, 0);
            shoulder("right", true);
            var input = PadInput.read(IDLE, 2, .15);
            check(input.roll() > .9, "RB supplies a positive roll input");
        }
        if (elapsed == 255) {
            check(pose.roll() > 8, "RB rolls the server airframe");
            shoulder("right", false);
            shoulder("left", true);
            check(PadInput.read(IDLE, 2, .15).roll() < -.9, "LB supplies a negative roll input");
        }
        lab.ShipCheck.reversal(elapsed-255,"RB-LB");
        if (elapsed == 270) {
            shoulder("left", false);
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), input("button/east")));
        }
        if (elapsed == 300) {
            check(FlyMeApi.currentVehicleStatus().orElseThrow().afterburner(),"B boost");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), input("button/east")));
            axis(5,1);
        }
        if(elapsed==315) axis(5,0);
        if(elapsed==345) {
            check(Math.abs(forwardSpeed(pose))<1,"LT stops");
            System.out.println("[PAD] acro spaceship passed both sticks, both shoulders, and both triggers");
            if (!dev.mcoo.aerobatics.integration.FlyMeCapabilities.coastAvailable()) return true;
            var cfg = AerobaticsClient.settings();
            cfg.shipBank = cfg.shipLevel = cfg.shipTether = false;
            axis(4,1);
        }
        if (elapsed==375) axis(4,0);
        if (elapsed==389) {
            check(forwardSpeed(pose)>40,"RT restored cruise");
            dispatch.accept(new LogicalSignal.ButtonPress(System.nanoTime(), input("button/north")));
            before = pose;
        }
        if (elapsed==398) axis(3, .90f);
        if (elapsed > 398 && elapsed < 473 && Math.abs(Math.IEEEremainder(pose.yaw()-before.yaw(),360)) > 155)
            axis(3, 0);
        if (elapsed==474) {
            axis(3, 0);
            double delta = Math.abs(Math.IEEEremainder(pose.yaw()-before.yaw(),360));
            double error = 20*Math.hypot(pose.velocityX()-before.velocityX(),pose.velocityZ()-before.velocityZ());
            System.out.println("[LAB] simulated Y coast turn="+delta+" horizontal velocity change="+error);
            check(delta>110 && error<1 && forwardSpeed(pose)<-12, "Y holds world velocity while turning");
            dispatch.accept(new LogicalSignal.ButtonRelease(System.nanoTime(), input("button/north")));
        }
        if (elapsed==536) {
            check(forwardSpeed(pose)>35,"cruise reacquired after releasing Y");
            System.out.println("[LAB] Y released, forward speed="+forwardSpeed(pose));
            return true;
        }
        return false;
    }

    private static double forwardSpeed(VehicleAttitude pose) {
        double yaw = Math.toRadians(pose.yaw());
        return 20 * (-pose.velocityX() * Math.sin(yaw) + pose.velocityZ() * Math.cos(yaw));
    }
}

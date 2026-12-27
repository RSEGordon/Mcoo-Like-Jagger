package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.control.FlightController;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;

/** Probe features rather than comparing versions: the preview and official APIs diverged. */
public final class FlyMeCapabilities {
    private FlyMeCapabilities() {}

    public static final boolean NATIVE_KEY_PRIORITY = has(FlightSimControlProvider.class, "priorityKeyMappings");
    public static final boolean WORKSHOP = present("GroundAdvancedTuning") && present("AirTuningAddon");

    public static boolean groundAvailable() {
        try {
            return has(Class.forName("dev.flymetothemcoo.api.GroundInputSink"), "requestDrift")
                    && has(CameraOverrideHandle.class, "setGroundLook", float.class, float.class);
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    public enum Garage { SERVER, PREVIEW, NONE }

    public static Garage garage() {
        if (present("GroundTuningAddon")) return Garage.SERVER;
        return present("GarageTuning") ? Garage.PREVIEW : Garage.NONE;
    }

    private static boolean present(String type) {
        try {
            Class.forName("dev.flymetothemcoo.api." + type);
            return true;
        } catch (ClassNotFoundException ignored) {
            return false;
        }
    }

    private static boolean has(Class<?> type, String name, Class<?>... args) {
        try {
            type.getMethod(name, args);
            return true;
        } catch (NoSuchMethodException | NoClassDefFoundError ignored) {
            return false;
        }
    }

    // Only resolve these types after the host has passed the ground API check.
    static final class Ground {
        static final boolean WHEELS = has(FlyMeApi.class, "getGroundWheelTelemetry", int.class, float.class);
        static final boolean SPIN = WHEELS && has(GroundWheelTelemetry.class, "spinning");
        static final boolean DRIVE = has(FlyMeApi.class, "currentDifferential");
        static final boolean HAS_PEDALS = has(GroundInputSink.class, "setBrakePressure", float.class);
        static final boolean HAS_TUNING = present("GroundTuning") && has(GroundInputSink.class, "setTuning", GroundTuning.class);
        static final boolean HAS_BOUNDS = has(GroundVehicleParams.class, "tuningBounds");
    }

    static final MethodHandle CAMERA_OFFSET = findCameraMethod("setThirdPersonOffset",
            float.class, float.class, float.class);
    static final MethodHandle VIEW_PITCH = findCameraMethod("setViewPitchOffset", float.class);
    static final MethodHandle VIEW_PITCH_LOCK = findCameraMethod("setViewPitchLocked", boolean.class);
    static final MethodHandle ROTOR_AXES = findExtendedInput("setRotorAxes", 5);
    static final MethodHandle SPACESHIP_AXES = findExtendedInput("setSpaceshipAxes", 6);
    static final boolean SHIP_CAMERA = findCameraMethod("setShipLook",float.class,float.class) != null;
    private static final MethodHandle COAST = findExtendedInput("coastSpaceship", 0);
    private static final MethodHandle COAST_AVAILABLE = channelQuery("shipCoastAvailable");
    private static final MethodHandle AERO_AVAILABLE = channelQuery("aeroAvailable");

    private static MethodHandle channelQuery(String name) {
        try {
            return MethodHandles.publicLookup().findStatic(FlyMeApi.class, name,
                    MethodType.methodType(boolean.class));
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }

    public static boolean coastAvailable() {
        return COAST != null && connected(COAST_AVAILABLE);
    }

    public static boolean aeroAvailable() {
        return connected(AERO_AVAILABLE);
    }

    private static boolean connected(MethodHandle query) {
        if (query == null) return false;
        try { return (boolean) query.invokeExact(); }
        catch (Throwable e) { throw new IllegalStateException(e); }
    }

    static void coast(AdvancedVehicleInputSink axes) {
        try { COAST.invokeExact(axes); }
        catch (Throwable e) { throw new IllegalStateException(e); }
    }

    private static MethodHandle findCameraMethod(String name, Class<?>... args) {
        try {
            MethodHandle request = MethodHandles.publicLookup().findVirtual(CameraOverrideHandle.class, name,
                    MethodType.methodType(boolean.class, args));
            return request.asType(request.type().changeReturnType(void.class));
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }

    private static MethodHandle findExtendedInput(String name, int axisCount) {
        try {
            Class<?>[] axes = new Class<?>[axisCount];
            Arrays.fill(axes, float.class);
            return MethodHandles.publicLookup().findVirtual(AdvancedVehicleInputSink.class, name,
                    MethodType.methodType(void.class, axes));
        } catch (NoSuchMethodException | IllegalAccessException ignored) {
            return null;
        }
    }

    static void setSpaceshipAxes(AdvancedVehicleInputSink axes, FlightController.Frame frame,
                                         float longitudinal, float strafe) {
        try {
            SPACESHIP_AXES.invokeExact(axes, frame.throttle(), frame.yaw(), frame.pitch(), frame.roll(),
                    longitudinal, strafe);
        } catch (RuntimeException | Error ex) {
            throw ex;
        } catch (Throwable ex) {
            throw new IllegalStateException("Cannot submit spaceship control", ex);
        }
    }
}

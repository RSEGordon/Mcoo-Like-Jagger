package dev.mcoo.aerobatics.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.LoggerFactory;

public final class Settings {
    public static final String SPACESHIP = "SPACESHIP";
    public static final double CAMERA_SIDE_LIMIT = 8;
    public static final double CAMERA_DISTANCE_LIMIT = 16;
    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    public boolean enabled;
    public boolean heliEnabled, heliHud = true;
    public static final double HELI_PITCH=.15, HELI_ROLL=.17, HELI_STEP=.030;
    public double heliPitch=HELI_PITCH, heliRoll=HELI_ROLL, heliResponse=.44, heliStep=HELI_STEP;
    public boolean groundEnabled;
    public boolean driftCamera = true;
    public boolean counterAssist = true;
    public boolean roadAbs, roadTcs, roadEsc, manualGears;
    public boolean dynamicCamera = true;
    public boolean racingHud = true;
    public boolean linkedEditor;
    public double frontBias, powerLock, coastLock;
    private java.util.Map<String, RoadSetup> cars = new java.util.HashMap<>();
    private transient String selectedCar;
    private transient RoadSetup defaults;

    private record RoadSetup(double gear, double drift, double brake, double suspension, double steering,
                             double curve, double right, double up, double distance, boolean follow,
                             boolean dynamic, boolean abs, boolean tcs, boolean esc, boolean counter, boolean manual,
                             double split, double power, double coast) {
        RoadSetup(Settings s) {
            this(s.groundGear,s.groundDrift,s.groundBrake,s.groundSuspension,s.groundSteering,s.groundCurve,
                    s.groundRight,s.groundUp,s.groundDistance,s.driftCamera,s.dynamicCamera,
                    s.roadAbs,s.roadTcs,s.roadEsc,s.counterAssist,s.manualGears,s.frontBias,s.powerLock,s.coastLock);
        }
        void apply(Settings s) {
            s.groundGear=gear; s.groundDrift=drift; s.groundBrake=brake; s.groundSuspension=suspension;
            s.groundSteering=steering; s.groundCurve=curve; s.groundRight=right; s.groundUp=up;
            s.groundDistance=distance; s.driftCamera=follow; s.dynamicCamera=dynamic;
            s.roadAbs=abs; s.roadTcs=tcs; s.roadEsc=esc; s.counterAssist=counter; s.manualGears=manual;
            s.frontBias=split; s.powerLock=power; s.coastLock=coast;
        }
    }

    /** Off-vehicle settings seed new vehicles. A visit alone never pins an override. */
    public void selectCar(String id) {
        if (java.util.Objects.equals(selectedCar,id)) return;
        if (selectedCar == null) defaults = new RoadSetup(this);
        selectedCar=id;
        (id==null ? defaults : cars.getOrDefault(id,defaults)).apply(this);
        validate();
    }

    public void rememberCar() {
        validate();
        if (selectedCar!=null) cars.put(selectedCar,new RoadSetup(this));
    }

    /** Detached draft. Editing a stored vehicle must never change the mounted one. */
    public Settings draft(String id) {
        var copy=new Settings();
        RoadSetup seed=selectedCar==null ? new RoadSetup(this) : defaults;
        (id.equals(selectedCar) ? new RoadSetup(this) : cars.getOrDefault(id,seed)).apply(copy);
        copy.validate();
        return copy;
    }

    public void saveTune(String id, Settings draft, Path file) throws IOException {
        var merged=draft(id);
        merged.groundGear=draft.groundGear;
        merged.groundDrift=draft.groundDrift;
        merged.groundBrake=draft.groundBrake;
        merged.groundSuspension=draft.groundSuspension;
        merged.groundSteering=draft.groundSteering;
        merged.frontBias=draft.frontBias;
        merged.powerLock=draft.powerLock;
        merged.coastLock=draft.coastLock;
        merged.validate();
        var next=new RoadSetup(merged);
        var old=cars.put(id,next);
        try { save(file); }
        catch (IOException e) {
            if (old==null) cars.remove(id); else cars.put(id,old);
            throw e;
        }
        if (id.equals(selectedCar)) next.apply(this);
    }
    public double groundCurve;
    public double groundGear, groundDrift, groundBrake, groundSuspension, groundSteering;
    public double groundRight, groundUp, groundDistance;
    @SerializedName(value = "spaceshipEnabled", alternate = {"dropletEnabled"})
    public boolean spaceshipEnabled = true;
    public boolean shipTether = true, shipLevel = true, shipHud = true;
    public double shipSensitivity = .15;
    public double landingHeight = 10;
    public boolean assist = true;
    public double sensitivity = 0.15;
    public double response = 0.16;
    public double damping = 0.45;
    public double trim;
    public double stickCurve;
    public double cameraRight;
    public double cameraUp;
    public double cameraDistance;

    public boolean enabledFor(String profile) {
        if ("HELICOPTER".equals(profile)) return heliEnabled;
        return SPACESHIP.equals(profile) ? spaceshipEnabled : enabled;
    }

    public void setEnabledFor(String profile, boolean value) {
        if ("HELICOPTER".equals(profile)) { heliEnabled=value; return; }
        if (SPACESHIP.equals(profile)) spaceshipEnabled = value;
        else enabled = value;
    }

    public static Settings load(Path path) {
        if (Files.exists(path)) {
            try (var in = Files.newBufferedReader(path)) {
                Settings result = JSON.fromJson(in, Settings.class);
                if (result != null) {
                    result.validate();
                    return result;
                }
            } catch (IOException | JsonParseException ex) {
                LoggerFactory.getLogger(Settings.class).warn("Cannot load {}, using defaults", path, ex);
            }
        }
        return new Settings();
    }

    private static double bound(double v, double min, double max, double fallback) {
        return Double.isFinite(v) ? Math.clamp(v, min, max) : fallback;
    }

    private void validate() {
        if (cars==null) cars=new java.util.HashMap<>();
        cars.values().removeIf(java.util.Objects::isNull);
        heliPitch=bound(heliPitch,.01,.5,HELI_PITCH);
        heliRoll=bound(heliRoll,.01,.5,HELI_ROLL);
        heliResponse=bound(heliResponse,.15,.85,.44);
        heliStep=bound(heliStep,.005,.05,HELI_STEP);
        shipSensitivity = bound(shipSensitivity,.01,1,.15);
        landingHeight = Math.round(bound(landingHeight,0,32,10));
        groundCurve = bound(groundCurve, -1, 1, 0);
        frontBias=bound(frontBias,-1,1,0);
        powerLock=bound(powerLock,-1,1,0);
        coastLock=bound(coastLock,-1,1,0);
        groundGear = bound(groundGear, -1, 1, 0);
        groundDrift = bound(groundDrift, -1, 1, 0);
        groundBrake = bound(groundBrake, -1, 1, 0);
        groundSuspension = bound(groundSuspension, -1, 1, 0);
        groundSteering = bound(groundSteering, -1, 1, 0);
        groundRight = bound(groundRight, -CAMERA_SIDE_LIMIT, CAMERA_SIDE_LIMIT, 0);
        groundUp = bound(groundUp, -CAMERA_SIDE_LIMIT, CAMERA_SIDE_LIMIT, 0);
        groundDistance = bound(groundDistance, -CAMERA_DISTANCE_LIMIT, CAMERA_DISTANCE_LIMIT, 0);
        sensitivity = bound(sensitivity, .01, 1, .15);
        response = bound(response, .05, .30, .16);
        damping = bound(damping, .10, .85, .45);
        trim = bound(trim, -15, 15, 0);
        stickCurve = bound(stickCurve, -1, 1, 0);
        cameraRight = bound(cameraRight, -CAMERA_SIDE_LIMIT, CAMERA_SIDE_LIMIT, 0);
        cameraUp = bound(cameraUp, -CAMERA_SIDE_LIMIT, CAMERA_SIDE_LIMIT, 0);
        cameraDistance = bound(cameraDistance, -CAMERA_DISTANCE_LIMIT, CAMERA_DISTANCE_LIMIT, 0);
    }

    public void save(Path path) throws IOException {
        validate();
        Files.createDirectories(path.toAbsolutePath().getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        RoadSetup active = new RoadSetup(this);
        try {
            if (selectedCar!=null) defaults.apply(this);
            Files.writeString(tmp, JSON.toJson(this));
        } finally { active.apply(this); }
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}

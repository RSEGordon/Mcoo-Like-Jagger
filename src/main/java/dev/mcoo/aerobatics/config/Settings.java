package dev.mcoo.aerobatics.config;

import com.google.gson.annotations.SerializedName;
import java.io.IOException;
import java.nio.file.Path;

public final class Settings implements Cloneable {
    public static final String SPACESHIP = "SPACESHIP";
    public static final double CAMERA_SIDE_LIMIT = 8;
    public static final double CAMERA_DISTANCE_LIMIT = 16;
    public boolean classicPanel;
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
    public double groundCurve;
    public double groundGear, groundDrift, groundBrake, groundSuspension, groundSteering;
    public double groundRight, groundUp, groundDistance;
    @SerializedName(value = "spaceshipEnabled", alternate = {"dropletEnabled"})
    public boolean spaceshipEnabled = true;
    public boolean shipTether = true, shipLevel = true, shipHud = true;
    public boolean shipBank = true, shipMotion = true, shipFov = true;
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

    private java.util.Map<String, RoadSetup> cars = new java.util.HashMap<>();
    private transient String selectedCar;
    private transient RoadSetup defaults;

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
        new RoadSetup(draft).applyTuning(merged);
        merged.validate();
        var next=new RoadSetup(merged);
        validate();
        var snapshot = snapshotForSave();
        snapshot.cars.put(id, next);
        SettingsStore.save(file, snapshot);
        cars.put(id, next);
        if (id.equals(selectedCar)) next.apply(this);
    }
    public boolean enabledFor(String profile) {
        if ("HELICOPTER".equals(profile)) return heliEnabled;
        return SPACESHIP.equals(profile) ? spaceshipEnabled : enabled;
    }

    public void setEnabledFor(String profile, boolean value) {
        if ("HELICOPTER".equals(profile)) { heliEnabled=value; return; }
        if (SPACESHIP.equals(profile)) spaceshipEnabled = value;
        else enabled = value;
    }

    public static Settings load(Path path) { return SettingsStore.load(path); }

    private static double bound(double v, double min, double max, double fallback) {
        return Double.isFinite(v) ? Math.clamp(v, min, max) : fallback;
    }

    void validate() {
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

    // All persisted fields except cars are scalars. RoadSetup values are immutable.
    // Serialize the defaults without temporarily replacing the mounted car's settings.
    private Settings snapshotForSave() {
        try {
            var copy = (Settings) super.clone();
            copy.cars = new java.util.HashMap<>(cars);
            if (selectedCar != null) defaults.apply(copy);
            copy.selectedCar = null;
            copy.defaults = null;
            return copy;
        } catch (CloneNotSupportedException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public void save(Path path) throws IOException {
        validate();
        SettingsStore.save(path, snapshotForSave());
    }
}

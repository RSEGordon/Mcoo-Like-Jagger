package dev.mcoo.aerobatics.config;

import java.nio.file.Files;
import java.nio.file.Path;

public final class SettingsTest {
    public static void main(String[] args) throws Exception {
        checkWorkshop();
        var link = new TuningLink();
        double[] original={-.35,.85,.65,.35,.55};
        for(int i=0;i<5;i++) {
            var full=link.move(original,i,1);
            var reverse=link.move(full,i,-1);
            for(int j=0;j<5;j++) {
                assert full[j]!=reverse[j] && Math.abs(full[j])<=1 && Math.abs(reverse[j])<=1;
            }
            assert java.util.Arrays.equals(original,link.move(reverse,i,original[i]));
        }
        link.reset();
        assert link.move(new double[5],1,1)[2]==.55;
        Path path = Files.createTempDirectory("aero-settings").resolve("config.json");
        Settings s = Settings.load(path);
        assert !s.enabled && s.assist;
        assert s.enabledFor("SPACESHIP") && !s.enabledFor("HELICOPTER");
        assert s.stickCurve == 0;
        assert s.cameraRight == 0 && s.cameraUp == 0 && s.cameraDistance == 0;
        s.enabled = true;
        s.setEnabledFor("SPACESHIP", false);
        s.assist = false;
        s.trim = -3.5;
        s.damping = Double.NaN;
        s.stickCurve = .65;
        s.cameraRight = -1.5;
        s.cameraUp = 20;
        s.cameraDistance = 3.2;
        s.save(path);
        s = Settings.load(path);
        assert s.enabled && !s.assist && s.trim == -3.5 && s.damping == .45;
        assert !s.enabledFor("SPACESHIP") && !s.enabledFor("HELICOPTER");
        s.setEnabledFor("HELICOPTER",true);
        s.heliStep=.02;
        s.groundGear=-.35;
        s.groundDrift=.85;
        s.groundBrake=.65;
        s.groundSuspension=99;
        s.groundSteering=Double.NaN;
        s.setEnabledFor("AIRPLANE",false);
        s.save(path);
        s=Settings.load(path);
        assert s.enabledFor("HELICOPTER") && !s.enabledFor("AIRPLANE") && s.heliStep==.02;
        assert s.groundGear==-.35 && s.groundDrift==.85 && s.groundBrake==.65 && s.groundSuspension==1 && s.groundSteering==0;
        assert s.stickCurve == .65;
        s.selectCar("car-1");
        s.manualGears=true;
        s.roadTcs=true;
        s.groundGear=.5;
        s.rememberCar();
        s.selectCar("car-2");
        assert !s.manualGears && s.groundGear==-.35;
        s.groundGear=-.8;
        s.dynamicCamera=false;
        s.rememberCar();
        s.save(path);
        s=Settings.load(path);
        assert s.groundGear==-.35;
        s.selectCar("car-1");
        assert s.manualGears && s.roadTcs && s.groundGear==.5 && s.dynamicCamera;
        var draft=s.draft("car-2");
        draft.frontBias=.42;
        draft.groundDrift=.23;
        draft.manualGears=true;
        assert s.draft("car-2").frontBias==0;
        s.saveTune("car-2",draft,path);
        assert s.frontBias==0 && s.groundGear==.5 && s.manualGears;
        s=Settings.load(path);
        s.selectCar("car-2");
        assert s.frontBias==.42 && s.groundDrift==.23 && !s.manualGears;
        assert !s.manualGears && !s.roadTcs && s.groundGear==-.8 && !s.dynamicCamera;
        s.selectCar(null);
        assert s.groundGear==-.35;
        assert s.cameraRight == -1.5 && s.cameraUp == 8 && s.cameraDistance == 3.2;
        // A pre-refactor profile must survive a garage edit, including unrelated controls.
        Files.writeString(path, """
                {"dropletEnabled":false,"groundGear":0.1,"cars":{"legacy":{
                  "gear":0.4,"split":0.2,"power":-0.3,"coast":0.7,"manual":true,
                  "abs":true,"follow":true,"right":1.5,"curve":0.25}}}
                """);
        s = Settings.load(path);
        s.selectCar("legacy");
        assert !s.spaceshipEnabled && s.groundGear == .4 && s.frontBias == .2;
        assert s.powerLock == -.3 && s.coastLock == .7 && s.driftCamera;
        draft = s.draft("legacy");
        draft.groundGear = -.2;
        draft.groundRight = 0;
        draft.roadAbs = false;
        try {
            s.saveTune("legacy", draft, path.resolve("not-a-directory.json"));
            throw new AssertionError("save must fail when the parent is a file");
        } catch (java.io.IOException expected) {
            assert s.groundGear == .4;
            s.selectCar(null);
            assert s.groundGear == .1;
            s.selectCar("legacy");
            assert s.groundGear == .4;
        }
        s.saveTune("legacy", draft, path);
        s = Settings.load(path);
        assert s.groundGear == .1;
        s.selectCar("legacy");
        assert s.groundGear == -.2 && s.manualGears && s.roadAbs && s.groundRight == 1.5 && s.groundCurve == .25;
        Files.writeString(path, "{\"sensitivity\":-2,\"response\":42,\"trim\":-99}");
        s = Settings.load(path);
        assert !s.enabled && s.assist && s.sensitivity == .01 && s.response == .30 && s.trim == -15;
        assert s.enabledFor("SPACESHIP");
        assert s.stickCurve == 0;
        assert s.cameraRight == 0 && s.cameraUp == 0 && s.cameraDistance == 0;
        Files.writeString(path, "{\"stickCurve\":-99}");
        assert Settings.load(path).stickCurve == -1;
        Files.writeString(path, "{bad");
        assert !Settings.load(path).enabled;
        Files.delete(path);
        Files.delete(path.getParent());
        System.out.println("Settings, persistence, workshop presets, page rollback and bounds passed");
    }

    private static void checkWorkshop() {
        var original = dev.flymetothemcoo.api.GroundAdvancedTuning.STOCK.toArray();
        var settings = new Settings();
        settings.groundGear = .35;
        var draft = new WorkshopDraft(settings,original,true);
        settings.groundGear = -.7;
        draft.restorePage(settings);
        assert settings.groundGear == .35;
        draft.select(WorkshopDraft.Page.TIRES);
        draft.apply(WorkshopDraft.Preset.DRIFT);
        assert draft.changes() == 6 && original[0] == 0;
        var before = draft.snapshot();
        draft.select(WorkshopDraft.Page.CHASSIS);
        draft.apply(WorkshopDraft.Preset.OFFROAD);
        assert draft.get(WorkshopDraft.Axis.HEIGHT) > 0 && draft.changes() == 15;
        draft.restorePage(settings);
        assert java.util.Arrays.equals(before, draft.snapshot());
        for (var preset : WorkshopDraft.Preset.values()) {
            for (var page : WorkshopDraft.Page.values()) {
                draft.select(page);
                draft.apply(preset);
            }
            var a = draft.snapshot();
            var api = dev.flymetothemcoo.api.GroundAdvancedTuning.fromArray(a,0);
            assert java.util.Arrays.equals(a,api.toArray());
            assert api.rideHeight() == draft.get(WorkshopDraft.Axis.HEIGHT);
            assert api.lowEndTorque() == draft.get(WorkshopDraft.Axis.TORQUE);
            assert api.lsdPreload() == draft.get(WorkshopDraft.Axis.PRELOAD);
        }
        var legacy = new WorkshopDraft(settings,original,false);
        legacy.set(WorkshopDraft.Axis.PRELOAD, .7f);
        legacy.set(WorkshopDraft.Axis.AERO_FRONT, -1);
        legacy.set(WorkshopDraft.Axis.TORQUE, Float.NaN);
        assert !legacy.changed();
    }
}

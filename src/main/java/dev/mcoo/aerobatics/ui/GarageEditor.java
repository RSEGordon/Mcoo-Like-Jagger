package dev.mcoo.aerobatics.ui;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import net.minecraft.client.Minecraft;

/** Official 1.8 editor. Never use the PR's local tuning snapshot as server state. */
public final class GarageEditor implements GroundTuningAddon {
    public static boolean register() {
        return FlyMeApi.registerGroundTuningAddon(new GarageEditor());
    }

    @Override public boolean overridesNativeEditor(GroundTuningContext context) {
        var cfg=AerobaticsClient.settings();
        // FlyMe calls the same hook for AIR and old ground packs without a layout.
        // Only an explicit drivetrain unambiguously identifies a ground vehicle.
        return cfg.groundEnabled && cfg.linkedEditor && !context.drivetrainType().isEmpty()
                && context.submitter()!=null;
    }

    @Override public void openEditor(GroundTuningContext car) {
        var b=car.bounds();
        var d=car.stockDifferential();
        var selection=new AerobaticsScreen.Selection(car.instanceId(),car.displayName(),
                new double[]{b.gearMin(),b.driftMin(),b.brakeMin(),b.suspensionMin(),b.steeringMin()},
                new double[]{b.gearMax(),b.driftMax(),b.brakeMax(),b.suspensionMax(),b.steeringMax()},
                new float[]{d.split(),d.accel(),d.coast()},draft(car),s->submit(car,s));
        Minecraft.getInstance().gui.setScreen(new AerobaticsScreen(selection));
    }

    static Settings draft(GroundTuningContext car) {
        var s=new Settings();
        var t=car.currentTuning();
        var offset=car.currentDifferentialOffset();
        s.groundGear=t.gearRatio(); s.groundDrift=t.driftBalance(); s.groundBrake=t.brakeBias();
        s.groundSuspension=t.suspension(); s.groundSteering=t.steeringRatio();
        s.frontBias=offset.split(); s.powerLock=offset.accel(); s.coastLock=offset.coast();
        return s;
    }

    static boolean submit(GroundTuningContext car, Settings s) {
        var tuning=GroundTuning.sanitize((float)s.groundGear,(float)s.groundDrift,(float)s.groundBrake,
                (float)s.groundSuspension,(float)s.groundSteering);
        var diff=Differential.offset("AWD".equals(car.drivetrainType())?(float)s.frontBias:0,
                (float)s.powerLock,(float)s.coastLock);
        return car.submit(tuning,diff,car.presetName());
    }
}

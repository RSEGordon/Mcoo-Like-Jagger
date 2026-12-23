package dev.mcoo.aerobatics.ui;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.config.WorkshopDraft;
import dev.mcoo.aerobatics.integration.FlyMeCapabilities;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.Minecraft;

/** Official 1.8/1.9 editor. Start each session from the server's instance snapshot. */
public final class GarageEditor implements GroundTuningAddon {
    public static boolean register() {
        return FlyMeApi.registerGroundTuningAddon(new GarageEditor());
    }

    @Override public boolean overridesNativeEditor(GroundTuningContext context) {
        var cfg=AerobaticsClient.settings();
        if (!cfg.groundEnabled || !cfg.linkedEditor || context.submitter() == null) return false;
        // 1.8 can dispatch aircraft through this hook. 1.9 splits the two registries.
        if (!FlyMeCapabilities.WORKSHOP && context.drivetrainType().isEmpty()) return false;
        var window = Minecraft.getInstance().getWindow();
        return !InputConstants.isKeyDown(window, GLFW.GLFW_KEY_LEFT_SHIFT)
                && !InputConstants.isKeyDown(window, GLFW.GLFW_KEY_RIGHT_SHIFT);
    }

    @Override public void openEditor(GroundTuningContext car) {
        var b=car.bounds();
        var d=car.stockDifferential();
        var draft = draft(car);
        var advanced = FlyMeCapabilities.WORKSHOP ? Workshop.open(car, draft) : null;
        var selection=new AerobaticsScreen.Selection(car.instanceId(),car.displayName(),
                new double[]{b.gearMin(),b.driftMin(),b.brakeMin(),b.suspensionMin(),b.steeringMin()},
                new double[]{b.gearMax(),b.driftMax(),b.brakeMax(),b.suspensionMax(),b.steeringMax()},
                car.drivetrainType().isEmpty() ? null : new float[]{d.split(),d.accel(),d.coast()},
                draft,s->submit(car,s,advanced),advanced);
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

    static boolean submit(GroundTuningContext car, Settings s, WorkshopDraft advanced) {
        var tuning=GroundTuning.sanitize((float)s.groundGear,(float)s.groundDrift,(float)s.groundBrake,
                (float)s.groundSuspension,(float)s.groundSteering);
        var diff=Differential.offset("AWD".equals(car.drivetrainType())?(float)s.frontBias:0,
                (float)s.powerLock,(float)s.coastLock);
        if (car.drivetrainType().isEmpty()) diff = car.currentDifferentialOffset();
        if (advanced != null && advanced.changed()) return Workshop.submit(car,tuning,diff,advanced);
        return car.submit(tuning,diff,car.presetName());
    }

    private static final class Workshop {
        static WorkshopDraft open(GroundTuningContext car, Settings draft) {
            return new WorkshopDraft(draft, car.currentAdvancedTuning().toArray(), !car.drivetrainType().isEmpty());
        }
        static boolean submit(GroundTuningContext car, GroundTuning tuning, Differential diff, WorkshopDraft draft) {
            return car.submit(tuning, diff, GroundAdvancedTuning.fromArray(draft.snapshot(), 0), car.presetName());
        }
    }
}

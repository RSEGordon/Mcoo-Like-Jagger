package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.*;
import java.util.function.BooleanSupplier;

/** Optional entry points unique to FlyMe PRs 9 and 10. */
public final class PreviewApi {
    private PreviewApi() {}
    public interface Editor {
        void open(String id, String name, double[] min, double[] max, float[] drive);
    }
    public static void register(BooleanSupplier enabled, Editor editor) {
        java.util.function.Consumer<GarageTuning> opener=car -> {
            if (!enabled.getAsBoolean()) return;
            var b=car.specs().bounds();
            var d=car.specs().differential();
            editor.open(car.instanceId(), car.name(),
                    new double[]{b.gearMin(),b.driftMin(),b.brakeMin(),b.suspensionMin(),b.steeringMin()},
                    new double[]{b.gearMax(),b.driftMax(),b.brakeMax(),b.suspensionMax(),b.steeringMax()},
                    d==null ? null : new float[]{d.front(),d.accel(),d.coast()});
        };
        String key="mcoo_like_jagger.ui.garage_tune";
        try {
            GarageTuning.register(key,opener,()->enabled.getAsBoolean()?null:"mcoo_like_jagger.ui.garage_disabled");
        } catch (NoSuchMethodError legacy) { GarageTuning.register(key,opener); }
    }
    public static void tune(GroundInputSink sink, float gear,float drift,float brake,float suspension,float steer) {
        sink.setTuning(new GroundTuning(gear,drift,brake,suspension,steer));
    }
    public static void differential(GroundInputSink sink,float split,float power,float coast) {
        sink.setDifferential(new Differential(split,power,coast));
    }
}

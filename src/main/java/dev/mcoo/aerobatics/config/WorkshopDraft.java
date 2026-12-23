package dev.mcoo.aerobatics.config;

import java.util.Arrays;

/** Per-open editor state. Keep the optional FlyMe 1.9 types out of the shared screen. */
public final class WorkshopDraft {
    public enum Page { BASIC, TIRES, CHASSIS, POWER }
    public enum Preset { STOCK, DRIFT, RACE, OFFROAD }

    // Declaration order is GroundAdvancedTuning.toArray() order. Presets are
    // normalized offsets, not physical units or promises of a particular lap time.
    public enum Axis {
        TIRE_FRONT(Page.TIRES, -.12f, -.10f, -.35f),
        TIRE_REAR(Page.TIRES, .24f, -.08f, -.35f),
        TORQUE(Page.POWER, .35f, -.12f, .40f),
        CAMBER_FRONT(Page.TIRES, -.30f, -.35f, -.05f),
        CAMBER_REAR(Page.TIRES, -.07f, -.22f, -.05f),
        TOE_FRONT(Page.TIRES, -.16f, -.08f, 0),
        TOE_REAR(Page.TIRES, -.08f, .10f, .07f),
        ARB_FRONT(Page.CHASSIS, .08f, .42f, -.34f),
        ARB_REAR(Page.CHASSIS, .42f, .32f, -.38f),
        SPRING_FRONT(Page.CHASSIS, .20f, .36f, -.34f),
        SPRING_REAR(Page.CHASSIS, .32f, .32f, -.30f),
        BUMP_FRONT(Page.CHASSIS, .08f, .24f, -.25f),
        BUMP_REAR(Page.CHASSIS, .14f, .20f, -.24f),
        REBOUND_FRONT(Page.CHASSIS, .17f, .30f, -.12f),
        REBOUND_REAR(Page.CHASSIS, .24f, .26f, -.10f),
        HEIGHT(Page.CHASSIS, -.14f, -.38f, .55f),
        AERO_FRONT(Page.POWER, .10f, .42f, 0),
        AERO_REAR(Page.POWER, .05f, .52f, 0),
        BRAKE_BIAS(Page.POWER, -.10f, .12f, .08f),
        BRAKE_PRESSURE(Page.POWER, .05f, .22f, -.12f),
        PRELOAD(Page.POWER, .50f, .22f, .28f);

        public final Page page;
        private final float drift, race, offroad;
        Axis(Page page, float drift, float race, float offroad) {
            this.page = page;
            this.drift = drift;
            this.race = race;
            this.offroad = offroad;
        }
        public int min() { return this == AERO_FRONT || this == AERO_REAR || this == PRELOAD ? 0 : -1; }
    }

    private final float[] original, values;
    private final RoadSetup basic;
    private final boolean drivetrain;
    private Page page = Page.BASIC;

    public WorkshopDraft(Settings initialSetup, float[] initial, boolean drivetrain) {
        if (initial.length != Axis.values().length) throw new IllegalArgumentException("Unexpected workshop layout");
        basic = new RoadSetup(initialSetup);
        original = initial.clone();
        values = initial.clone();
        this.drivetrain = drivetrain;
    }

    public Page page() { return page; }
    public void select(Page page) { this.page = page; }
    public boolean editable(Axis axis) { return axis != Axis.PRELOAD || drivetrain; }
    public float get(Axis axis) { return values[axis.ordinal()]; }
    public void set(Axis axis, float value) {
        if (editable(axis) && Float.isFinite(value)) values[axis.ordinal()] = Math.clamp(value, axis.min(), 1);
    }
    public float[] snapshot() { return values.clone(); }
    public boolean changed() { return !Arrays.equals(original, values); }
    public int changes() {
        int count = 0;
        for (int i = 0; i < values.length; i++) if (values[i] != original[i]) count++;
        return count;
    }
    public void restorePage(Settings draft) {
        if (page == Page.BASIC) basic.applyTuning(draft);
        for (var axis : Axis.values()) if (axis.page == page) set(axis, original[axis.ordinal()]);
    }
    public void apply(Preset preset) {
        for (var axis : Axis.values()) {
            if (axis.page != page) continue;
            set(axis, switch (preset) {
                case STOCK -> 0;
                case DRIFT -> axis.drift;
                case RACE -> axis.race;
                case OFFROAD -> axis.offroad;
            });
        }
    }
}

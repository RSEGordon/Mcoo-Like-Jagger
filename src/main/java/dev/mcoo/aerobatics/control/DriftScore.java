package dev.mcoo.aerobatics.control;

/** Session-local scoring at 20 Hz. Rendering never advances the clock. */
public final class DriftScore {
    private double points;
    private int activeTicks, grace, flash;
    private long total, banked;

    public void tick(boolean drifting, boolean grounded, float kmh, float angle) {
        if (flash>0) flash--;
        float degrees=Math.abs(angle);
        if (drifting && grounded && Float.isFinite(kmh) && Float.isFinite(angle)
                && kmh>=25 && degrees>=8 && degrees<75) {
            double quality=Math.min(1, degrees/35.0)*Math.min(1,(75-degrees)/20.0);
            points += kmh*quality*multiplier()/20;
            if (degrees>=20 && degrees<=55) activeTicks++;
            grace=60;
            flash=0;
        } else if (grace>0 && --grace==0) {
            banked=chain();
            total+=banked;
            points=activeTicks=0;
            flash=50;
        }
    }

    public long chain() { return Math.round(points); }
    public long total() { return total; }
    public long award() { return flash>0 ? banked : 0; }
    public int grace() { return grace; }
    public float multiplier() { return Math.min(5,1+.5f*(activeTicks/40)); }
    public void breakChain() { points = 0; activeTicks = grace = flash = 0; }
    public void reset() { points=0; activeTicks=grace=flash=0; total=banked=0; }
}

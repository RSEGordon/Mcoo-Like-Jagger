package dev.mcoo.aerobatics.control;

/** Classifies observed motion, without assuming the server supports spins. */
public final class SlideMonitor {
    public enum State { NORMAL, LIMIT, SPIN }
    private State state = State.NORMAL;
    private boolean armed;

    public State update(boolean grounded, boolean reverse, double speed, float forward, float angle) {
        return update(grounded, reverse, speed, forward, angle, null);
    }

    public State update(boolean grounded, boolean reverse, double speed, float forward, float angle, Boolean serverSpin) {
        if (Boolean.TRUE.equals(serverSpin)) {
            armed = false;
            return state = State.SPIN;
        }
        if (serverSpin != null && state == State.SPIN) reset();
        if (!grounded || reverse || !Double.isFinite(speed) || !Float.isFinite(forward)
                || !Float.isFinite(angle) || speed < 2) {
            reset();
            return state;
        }
        float slip = Math.abs(angle);
        if (state == State.SPIN) {
            if (forward > 2 && slip < 25) reset();
        } else if (serverSpin == null && armed && (slip >= 75 || forward < -1)) {
            state = State.SPIN;
        } else if (speed >= 8 && forward > 0 && slip >= 55) {
            state = State.LIMIT;
            armed = true;
        } else if (slip < 45 || speed < 5) {
            reset();
        }
        return state;
    }

    public void reset() {
        state = State.NORMAL;
        armed = false;
    }
}

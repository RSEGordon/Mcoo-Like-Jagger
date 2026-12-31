package dev.mcoo.aerobatics.control;

import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.input.PilotAxes;

/** Per-driver 20 Hz input shaping. All speeds are m/s. */
public final class RoadControl {
    public static float stick(float raw, double curve, float slip, float speed) {
        float travel=Math.clamp((Math.abs(raw)-.08f)/.92f,0,1);
        float shaped=PadInput.shape(Math.copySign(travel,raw),curve);
        // Preserve full lock. Give the catch a direct, fine-grained midrange and soften
        // small highway corrections only while the tyres are tracking.
        float slide=Math.clamp((Math.abs(slip)-3)/15,0,1);
        float gain=raw*slip>0 ? .16f*slide : 0;
        gain-=.28f*(1-slide)*Math.clamp((speed-10)/24,0,1);
        return shaped*(1+gain*(1-Math.abs(shaped)));
    }
    private enum Box {
        STREET(7000,5,.275f,.44f,.60f,.75f,.88f,1), RACE(8500,2,.29f,.46f,.63f,.78f,.90f,1),
        DRIFT(8000,4,.33f,.54f,.73f,.88f,1), OFFROAD(5500,7,.23f,.41f,.61f,.81f,1),
        FORMULA(15000,1,.25f,.38f,.51f,.63f,.74f,.84f,.93f,1);
        final int redline, delay;
        final float[] limits;
        Box(int redline,int delay,float... limits) {
            this.redline=redline; this.delay=delay; this.limits=limits;
        }
    }

    private Box box = Box.STREET;
    private int gear, shifting, cooldown;
    private boolean lastUp, lastDown, initialized, manual;
    private float brakeScale=1, driveScale=1, previousSlip;
    private float footPressure;
    // FlyMe publishes one accumulated wheel angle, not four shaft speeds.
    // Average over two 10 Hz frames. Only use this proxy with confirmed drive slip.
    private final float[] angles = new float[4];
    private int angleSamples, angleIndex;
    private float rimSpeed;
    private boolean slippingRpm;

    public void sampleWheels(float degrees, float radius) {
        if (!Float.isFinite(degrees) || !Float.isFinite(radius) || radius <= 0) {
            angleSamples=angleIndex=0;
            rimSpeed=0;
            return;
        }
        if (angleSamples == angles.length) {
            rimSpeed=(float)(Math.toRadians(degrees-angles[angleIndex])*radius*20/angles.length);
        } else angleSamples++;
        angles[angleIndex]=degrees;
        angleIndex=(angleIndex+1)%angles.length;
    }

    /** Four ticks to full pressure while moving; keep FlyMe's digital launch gesture at rest. */
    public float footBrake(boolean pressed, float speed) {
        footPressure = !pressed ? 0 : Math.abs(speed) < 1.2f ? 1 : Math.min(1, footPressure + .25f);
        return footPressure;
    }
    public float gas, pressure, steering;
    public boolean abs, tcs, esc, counter, limiting;
    public int rpm;
    public int redline() { return box.redline; }
    public int gear() { return gear+1; }

    public void reset() {
        rpm=0;
        slippingRpm=false;
        sampleWheels(Float.NaN,0);
        footPressure=0;
        steering=0;
        initialized=lastUp=lastDown=false;
        gear=shifting=cooldown=0;
        brakeScale=driveScale=1;
        previousSlip=0;
    }

    public void step(Settings cfg, String profile, float top, float speed, float slip, boolean grounded,
                     float throttle, float brake, float steer, boolean hand, boolean up, boolean down,
                     float wheelSpin, float skid) {
        step(cfg, profile, top, speed, Math.abs(speed), slip, grounded, throttle, brake, steer, hand, up, down, wheelSpin, skid, false);
    }

    public void step(Settings cfg, String profile, float top, float speed, float slip, boolean grounded,
                     float throttle, float brake, float steer, boolean hand, boolean up, boolean down,
                     float wheelSpin, float skid, boolean spinning) {
        step(cfg, profile, top, speed, Math.abs(speed), slip, grounded, throttle, brake, steer, hand, up, down, wheelSpin, skid, spinning, false);
    }

    public void step(Settings cfg, String profile, float top, float speed, float motionSpeed, float slip, boolean grounded,
                     float throttle, float brake, float steer, boolean hand, boolean up, boolean down,
                     float wheelSpin, float skid, boolean spinning) {
        step(cfg, profile, top, speed, motionSpeed, slip, grounded, throttle, brake, steer, hand, up, down, wheelSpin, skid, spinning, false);
    }

    public void step(Settings cfg, String profile, float top, float speed, float motionSpeed, float slip, boolean grounded,
                     float throttle, float brake, float steer, boolean hand, boolean up, boolean down,
                     float wheelSpin, float skid, boolean spinning, boolean recovery) {
        float previousSteer = steering;
        gas=throttle; pressure=brake; steering=steer;
        abs=tcs=esc=counter=limiting=false;
        boolean moving=grounded && motionSpeed>2 && !hand;
        if (cfg.roadAbs && moving && brake>.05f && skid>=0) {
            // One short pressure release per skid. Repeated samples of the same
            // 10 Hz wheel frame must not compound into a near-total brake cut.
            brakeScale=skid>.18f ? .48f : Math.min(1,brakeScale+.18f);
            pressure*=brakeScale;
            abs=brakeScale<1;
        } else brakeScale=1;
        // A spun car can be sliding backwards while its driven tyres spin forwards.
        if (cfg.roadTcs && grounded && (speed>=0 || spinning) && !hand && throttle>.05f && wheelSpin>=0) {
            driveScale=wheelSpin>.16f ? Math.max(.22f,driveScale-.22f) : Math.min(1,driveScale+.055f);
            gas*=driveScale;
            tcs=driveScale<1;
        } else driveScale=1;
        float risk=Math.abs(slip)+Math.clamp((Math.abs(slip)-previousSlip)*2,0,9);
        previousSlip=Math.abs(slip);
        if (moving && cfg.roadEsc && Math.abs(slip)>5 && risk>7 && gas>0) {
            gas*=Math.clamp(1-(risk-7)/13,0,1);
            esc=true;
        }
        if (moving && cfg.counterAssist && Math.abs(slip)>18) {
            float correction=Math.min(.55f,(Math.abs(slip)-18)/48);
            float sign=Math.signum(slip);
            if (steer*sign<correction) {
                steering=sign*Math.min(correction,steer*sign+correction);
                counter=true;
            }
        }

        // Bound a stick flick or combined assist only while adding opposite lock.
        // Never delay releasing the correction, including when the driver lifts the stick.
        if (grounded && motionSpeed > 2 && Math.abs(slip) > 8 && steering * slip > 0) {
            float sign = Math.signum(slip);
            float before = previousSteer * sign;
            float limit = before < 0 ? Math.min(0, before + PilotAxes.UNWIND_STEP) : before + PilotAxes.COUNTER_RAMP;
            steering = sign * Math.min(steering * sign, limit);
        }

        Box next=switch(profile) {
            case "FORMULA" -> Box.FORMULA;
            case "DRIFT" -> Box.DRIFT;
            case "OFFROAD" -> Box.OFFROAD;
            case "RACE" -> Box.RACE;
            default -> Box.STREET;
        };
        if (!(top>0) || !Float.isFinite(top)) { rpm=0; slippingRpm=false; return; }
        float fraction=Math.max(0,speed)/top;
        boolean powered=grounded && gas>.05f && brake<=.05f;
        boolean freeRev=powered && hand && skid>.5f && (spinning || Math.abs(slip)>5);
        boolean wheelspin=powered && !hand && spinning && wheelSpin>.05f;
        boolean detached=freeRev || wheelspin || (powered && spinning && skid>.5f);
        // Do not interpret the locked axle or the first samples after release
        // as an instant downshift. Negative travel during a spin is not reverse.
        boolean haveRim=wheelspin && rimSpeed>0 && rimSpeed<=top+25;
        float driveFraction=haveRim ? Math.max(fraction,rimSpeed/top) : fraction;
        if (!initialized || box!=next || manual!=cfg.manualGears) {
            rpm=0;
            slippingRpm=false;
            box=next;
            manual=cfg.manualGears;
            cooldown=shifting=0;
            gear=0;
            while(gear+1<box.limits.length && driveFraction>box.limits[gear]*.94f) gear++;
            initialized=true;
        }
        boolean changeUp=up && !lastUp && !down, changeDown=down && !lastDown && !up;
        lastUp=up; lastDown=down;
        if (cooldown>0) cooldown--;
        if (!spinning && (speed<-.3f || (!cfg.manualGears && speed<.5f))) gear=0;
        int target=gear;
        boolean recoveryShift = recovery && !hand && throttle>.05f
                && motionSpeed>2 && Math.abs(speed)<Math.min(top*.5f,15f);
        if (cfg.manualGears && shifting==0 && speed>=-.3f) {
            if (changeUp && gear+1<box.limits.length) target++;
            if (changeDown && gear>0 && fraction<=box.limits[gear-1]) target--;
        } else if (!cfg.manualGears && cooldown==0 && grounded && !hand && (Math.abs(slip)<12 || recoveryShift)
                && !(throttle>.05f && brake>.05f)) {
            float shiftFraction = recoveryShift ? fraction : driveFraction;
            if (!recoveryShift && gear+1<box.limits.length && shiftFraction>=box.limits[gear]*(.76f+.19f*throttle)) target++;
            else if (gear>0 && (!detached || recoveryShift)
                    && shiftFraction<box.limits[gear-1]*(throttle>.85f?.72f:.56f)) target--;
        }
        if (gear!=target) {
            // Keep power on automatic downshifts so a slowing vehicle on sand
            // does not trigger a cascade of additional throttle cuts.
            shifting = !manual && target < gear ? 0 : box.delay;
            gear=target;
            cooldown=box.delay+4;
        }
        float ratio=fraction/box.limits[gear];
        // A simulated AT cut must not cancel an actual powered slide. The driver
        // and traction control still own torque, and manual cuts remain intentional.
        if (spinning && !manual) {
            shifting=0;
        } else if (shifting>0) {
            shifting--;
            if (!hand && brake<=.05f) gas=0;
        } else if (speed>=0 && !hand && gear+1<box.limits.length && ratio>=1 && gas>0) {
            limiting=true;
            gas=0;
        }
        // Estimate engine revs separately from the road-speed limiter. With a
        // locked axle under power the clutch can slip while the engine revs.
        int rolling=Math.max(900,Math.round(Math.min(1,ratio)*box.redline));
        int requested=rolling;
        if (detached && gas>0) {
            int unloaded=900+Math.round((box.redline-900)*gas);
            int coupled=haveRim ? Math.round(box.redline*Math.min(1,driveFraction/box.limits[gear])) : unloaded;
            requested=Math.max(rolling,Math.min(unloaded,coupled));
        }
        if (rpm>0 && (detached || slippingRpm)) {
            int delta=requested-rpm;
            rpm+=Math.clamp(delta,-box.redline/16,box.redline/10);
        } else rpm=requested;
        slippingRpm=detached || rpm!=rolling;
        rimSpeed=0;
    }
}

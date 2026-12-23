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
    public float gas, pressure, steering;
    public boolean abs, tcs, esc, counter, limiting;
    public int rpm;
    public int redline() { return box.redline; }
    public int gear() { return gear+1; }

    public void reset() {
        steering=0;
        initialized=lastUp=lastDown=false;
        gear=shifting=cooldown=0;
        brakeScale=driveScale=1;
        previousSlip=0;
    }

    public void step(Settings cfg, String profile, float top, float speed, float slip, boolean grounded,
                     float throttle, float brake, float steer, boolean hand, boolean up, boolean down,
                     float wheelSpin, float skid) {
        float previousSteer = steering;
        gas=throttle; pressure=brake; steering=steer;
        abs=tcs=esc=counter=limiting=false;
        boolean forward=grounded && speed>2 && !hand;
        if (cfg.roadAbs && forward && brake>.05f && skid>=0) {
            // One short pressure release per skid. Repeated samples of the same
            // 10 Hz wheel frame must not compound into a near-total brake cut.
            brakeScale=skid>.18f ? .48f : Math.min(1,brakeScale+.18f);
            pressure*=brakeScale;
            abs=brakeScale<1;
        } else brakeScale=1;
        if (cfg.roadTcs && grounded && speed>=0 && !hand && throttle>.05f && wheelSpin>=0) {
            driveScale=wheelSpin>.16f ? Math.max(.22f,driveScale-.22f) : Math.min(1,driveScale+.055f);
            gas*=driveScale;
            tcs=driveScale<1;
        } else driveScale=1;
        float risk=Math.abs(slip)+Math.clamp((Math.abs(slip)-previousSlip)*2,0,9);
        previousSlip=Math.abs(slip);
        if (forward && cfg.roadEsc && Math.abs(slip)>5 && risk>7 && gas>0) {
            gas*=Math.clamp(1-(risk-7)/13,0,1);
            esc=true;
        }
        if (forward && cfg.counterAssist && Math.abs(slip)>18) {
            float correction=Math.min(.55f,(Math.abs(slip)-18)/48);
            float sign=Math.signum(slip);
            if (steer*sign<correction) {
                steering=sign*Math.min(correction,steer*sign+correction);
                counter=true;
            }
        }

        // Bound a stick flick or combined assist only while adding opposite lock.
        // Never delay releasing the correction, including when the driver lifts the stick.
        if (grounded && speed > 2 && Math.abs(slip) > 8 && steering * slip > 0) {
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
        if (!(top>0) || !Float.isFinite(top)) { rpm=0; return; }
        float fraction=Math.max(0,speed)/top;
        if (!initialized || box!=next || manual!=cfg.manualGears) {
            box=next;
            manual=cfg.manualGears;
            cooldown=shifting=0;
            gear=0;
            while(gear+1<box.limits.length && fraction>box.limits[gear]*.94f) gear++;
            initialized=true;
        }
        boolean changeUp=up && !lastUp && !down, changeDown=down && !lastDown && !up;
        lastUp=up; lastDown=down;
        if (cooldown>0) cooldown--;
        if (speed<-.3f || (!cfg.manualGears && speed<.5f)) gear=0;
        int target=gear;
        if (cfg.manualGears && shifting==0 && speed>=-.3f) {
            if (changeUp && gear+1<box.limits.length) target++;
            if (changeDown && gear>0 && fraction<=box.limits[gear-1]) target--;
        } else if (!cfg.manualGears && cooldown==0 && grounded && !hand && Math.abs(slip)<12
                && !(throttle>.05f && brake>.05f)) {
            if (gear+1<box.limits.length && fraction>=box.limits[gear]*(.76f+.19f*throttle)) target++;
            else if (gear>0 && fraction<box.limits[gear-1]*(throttle>.85f?.72f:.56f)) target--;
        }
        if (gear!=target) {
            // Keep power on automatic downshifts so a slowing vehicle on sand
            // does not trigger a cascade of additional throttle cuts.
            shifting = !manual && target < gear ? 0 : box.delay;
            gear=target;
            cooldown=box.delay+4;
        }
        float ratio=fraction/box.limits[gear];
        rpm=Math.max(900,Math.round(Math.min(1,ratio)*box.redline));
        if (shifting>0) {
            shifting--;
            if (!hand && brake<=.05f) gas=0;
        } else if (speed>=0 && !hand && gear+1<box.limits.length && ratio>=1 && gas>0) {
            limiting=true;
            gas=0;
        }
    }
}

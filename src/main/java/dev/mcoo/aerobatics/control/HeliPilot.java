package dev.mcoo.aerobatics.control;

import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.api.FlightSimContext;
import dev.flymetothemcoo.api.RotorStatus;
import dev.mcoo.aerobatics.config.Settings;

/** Absolute collective and body-rate commands for the negotiated helicopter channel. */
public final class HeliPilot {
    private float collective, yaw, pitch, roll;
    private boolean initialized, hover, recovering, lastHover;
    private boolean captureAltitude, capturePosition;
    private double x, y, z;
    private double pendingX, pendingY, intentX, intentY;
    private float torqueTrim;
    private int cyclicIdle;
    private boolean lastLevel;
    private double previousBank = Double.NaN, bankRate, rollDirection;
    private float manualCollective;

    public void clearMouse() {
        pendingX = pendingY = intentX = intentY = 0;
    }

    public void reset() {
        clearMouse();
        initialized = hover = recovering = lastHover = false;
        collective = yaw = pitch = roll = torqueTrim = 0;
        cyclicIdle = 0;
        lastLevel = false;
        previousBank = Double.NaN;
        bankRate = rollDirection = 0;
    }

    public float collective() { return collective; }
    public boolean hovering() { return hover; }
    private static float axis(double x) { return (float)Math.clamp(x,-1,1); }
    private static float approach(float current, float goal, double response) {
        if (current*goal < 0) goal = 0;
        return Math.abs(current-goal)<.006 ? goal : current+(goal-current)*(float)response;
    }
    private static float ease(float current, float goal, double response) {
        return Math.abs(current-goal)<.006 ? goal : current+(goal-current)*(float)response;
    }

    private static double smooth(double t) {
        t = Math.clamp(t, 0, 1);
        return t*t*(3-2*t);
    }

    private static float levelRate(float degrees, float rate, double gain) {
        double offset = Math.max(0, Math.abs(degrees) - .25);
        return axis(-Math.copySign(offset, degrees) * gain / rate);
    }

    private static float cyclicRate(float current, float goal, double response, boolean manual) {
        // The pilot can arrest a rotation faster than the hands-off stabilizer.
        if (manual && current*goal < 0) response = Math.max(.58, response);
        return ease(current, goal, response);
    }

    public FlightController.Frame sample(FlightSimContext c, FlightControlCapabilities caps, RotorStatus rotor,
            Settings s, float lever, float pedals, float forward, float right, double dx, double dy,
            boolean hold, boolean level, boolean fine) {
        return sample(c,caps,rotor,s,lever,pedals,forward,right,dx,dy,hold,level,fine,Double.NaN);
    }

    // Missing terrain telemetry must not be interpreted as zero clearance.
    private static double urgency(FlightSimContext c, double agl, double vertical) {
        if (!Double.isFinite(agl) || agl < 0) return 0;
        double descent = Math.max(0, -20*c.velocityY());
        // A banked rotor needs extra clearance even before a descent registers.
        double reserve = 30 * smooth((.5-vertical)/1.5);
        return 1 - smooth((agl - 4 - reserve - 1.5*descent) / (12 + reserve + 2*descent));
    }

    public FlightController.Frame sample(FlightSimContext c, FlightControlCapabilities caps, RotorStatus rotor,
            Settings s, float lever, float pedals, float forward, float right, double dx, double dy,
            boolean hold, boolean level, boolean fine, double agl) {
        if (!initialized) {
            collective = c.onGround() ? 0 : rotor == null ? .75f : rotor.collective();
            initialized = true;
        }
        intentX = intentX*.8 + dx;
        intentY = intentY*.8 + dy;
        boolean activeCyclic = Math.hypot(forward,right)>.025 || Math.hypot(dx,dy)>.5;
        boolean powered = rotor != null && rotor.governorActive();
        // Fold equivalent Euler representations after a loop before comparing bank angles.
        boolean folded = Math.abs(c.pitch()) > 90;
        float nose = (float)(folded ? FlightController.wrap(180-c.pitch()) : c.pitch());
        float bank = (float)FlightController.wrap(c.roll() + (folded ? 180 : 0));
        double vertical = Math.cos(Math.toRadians(nose))*Math.cos(Math.toRadians(bank));
        boolean upright = vertical > .7;
        double danger = urgency(c, agl, vertical);
        double step = FlightController.wrap(bank-previousBank);
        previousBank = bank;
        bankRate = Math.abs(step) <= 4*caps.rollRate() && !c.onGround()
                ? .65*bankRate + .35*step : 0;
        cyclicIdle = activeCyclic || c.onGround() ? 0 : Math.min(30,cyclicIdle+1);
        boolean wasHover = hover;
        if (hold && !lastHover) {
            clearMouse();
            hover = !hover && !c.onGround() && upright;
            x=c.x(); y=c.y(); z=c.z();
            captureAltitude = capturePosition = true;
            if (recovering) collective=manualCollective;
            recovering=false;
        }
        lastHover=hold;
        boolean override = activeCyclic || Math.abs(lever)>.025;
        if (level && !lastLevel && !c.onGround() && !override && !recovering) {
            manualCollective = hover && powered ? rotor.hoverCollective() : collective;
            recovering=true;
            clearMouse();
        }
        lastLevel=level;
        if (recovering && (c.onGround() || override || (!powered && vertical>.9999))) {
            collective=manualCollective;
            recovering=false;
        }
        if (recovering && powered && vertical>.995) {
            recovering=false;
            hover=true;
            capturePosition=captureAltitude=true;
        }
        if (recovering || !upright || c.onGround()
                || rotor!=null && !rotor.governorActive()) hover=false;
        if (wasHover && !hover && !c.onGround() && (rotor==null || rotor.governorActive())) {
            collective = rotor==null ? .75f : rotor.hoverCollective();
        }
        float gain = fine ? .35f : 1;
        if (!hover) collective = Math.clamp(collective + (float)s.heliStep*lever*gain,0f,1f);
        // Counter most of the short torque transient, leaving some pedal feedback.
        float torque = rotor!=null && rotor.governorActive() ? rotor.torque() : 0;
        torqueTrim += (torque-torqueTrim)*.12f;
        float trim = c.onGround() ? 0 : (torque-torqueTrim)*.16f;
        double heading = Math.toRadians(c.yaw()), sin=Math.sin(heading), cos=Math.cos(heading);
        double speed = 20*(-sin*c.velocityX()+cos*c.velocityZ());
        float coordination = 0;
        if (!hover && upright && !recovering && speed>4) {
            coordination = (float)(Math.sin(Math.toRadians(bank))*Math.min(1,(speed-4)/8)
                    * .42 * (1-Math.abs(pedals)));
        }
        float demand = axis(pedals*gain + trim + coordination);
        yaw = approach(yaw,demand,Math.abs(demand)<.03 ? .65 : s.heliResponse);
        if (hover || recovering || c.onGround()) {
            pendingX = pendingY = 0;
        } else {
            // Limit queued motion to two frames and discard it immediately when reversing.
            pendingX = Math.clamp((pendingX*dx<0?0:pendingX)+dx*s.heliRoll/Math.max(.1,caps.rollRate()),-2,2);
            pendingY = Math.clamp((pendingY*dy<0?0:pendingY)+dy*s.heliPitch/Math.max(.1,caps.pitchRate()),-2,2);
        }
        float mx=axis(pendingX*.72), my=axis(pendingY*.72);
        pendingX-=mx;
        pendingY-=my;
        float p = axis(forward-my)*gain;
        float r = axis(right+mx)*gain;
        double coast = 0;
        if (hover || recovering || cyclicIdle==0 || Math.abs(bank)<90) rollDirection=0;
        if (!hover && !recovering && !c.onGround() && cyclicIdle > 0) {
            double tilt = Math.toDegrees(Math.acos(Math.clamp(vertical,-1,1)));
            double steep = smooth((tilt-32)/48);
            double window = steep*(1-danger);
            // Coast briefly, then damp the rotation before feeding in recovery.
            coast = window*(1-smooth((cyclicIdle-5)/8.0));
            double weight = smooth((cyclicIdle-10*window)/(9-5*danger));
            double horizontal = 20*Math.hypot(c.velocityX(),c.velocityZ());
            double gainSas = .075 - .030*smooth((horizontal-2)/12) + .025*danger;
            // Commit once per release, including across the +/-180 degree seam.
            if (cyclicIdle==1 && Math.abs(bank)>=90) {
                double lead = Math.clamp(bankRate*24,-65,65)*(1-danger);
                rollDirection = Math.signum(FlightController.wrap(-bank-lead));
                if (rollDirection==0) rollDirection = -Math.signum(bank);
            }
            if (danger>.8 && Math.abs(bank)<165) rollDirection=0;
            double distance = bank;
            if (rollDirection*bank>0) distance -= 360*rollDirection;
            // Body pitch has little vertical authority at knife-edge; roll out first.
            float targetPitch = levelRate(nose,caps.pitchRate(),gainSas)* (float)Math.max(0,Math.cos(Math.toRadians(bank)));
            float targetRoll = levelRate((float)distance,caps.rollRate(),gainSas*1.12);
            p = (float)(p + (targetPitch-p)*weight);
            r = (float)(r + (targetRoll-r)*weight);
        }
        if (hover) {
            // In hover the cyclic and collective command local travel, not accumulated bank or pitch.
            float up = Math.abs(lever)>.025 ? lever*gain : 0;
            float moveForward = axis(forward-(Math.abs(intentY)>2 ? intentY*s.heliPitch/6 : 0))*gain;
            float moveRight = axis(right+(Math.abs(intentX)>2 ? intentX*s.heliRoll/6 : 0))*gain;
            boolean moving = Math.hypot(moveForward,moveRight)>.04;
            // Capture where braking actually ends, not the position several meters behind us.
            if (up!=0 || captureAltitude) {
                y=c.y();
                captureAltitude=up!=0 || Math.abs(c.velocityY())>.009;
            }
            if (moving || capturePosition) {
                x=c.x(); z=c.z();
                capturePosition=moving || Math.hypot(c.velocityX(),c.velocityZ())>.02;
            }
            double ax = .9*(x-c.x())-38*c.velocityX(), az = .9*(z-c.z())-38*c.velocityZ();
            double targetPitch=Math.clamp(-sin*ax+cos*az+(moving?16*moveForward:0),-22,22);
            double targetRoll=Math.clamp(-cos*ax-sin*az+(moving?16*moveRight:0),-22,22);
            p=FlightController.attitude(targetPitch-nose,caps.pitchRate());
            r=FlightController.attitude(targetRoll-bank,caps.rollRate());
            double base=rotor==null ? .75 : rotor.hoverCollective();
            collective=(float)Math.clamp(base/vertical+.055*(y-c.y())-2.0*c.velocityY()+up*(up>0?.24:.32),0,1);
        } else if (recovering) {
            var f=FlightController.levelBody(c,caps,collective,yaw,0);
            p=f.pitch(); r=f.roll();
            if (powered) {
                // Unload an inverted rotor; add collective only as thrust points up.
                double brake = rotor.hoverCollective()/Math.max(.3, vertical) - 2*c.velocityY();
                collective = (float)(smooth(vertical/.5)*Math.clamp(brake,0,1));
            }
        }
        boolean assisted = hover || recovering;
        double cyclicResp = assisted ? Math.max(.55, s.heliResponse) : s.heliResponse;
        cyclicResp += (.10 - cyclicResp)*coast;
        boolean manual = !assisted && activeCyclic;
        pitch=c.onGround()?0:cyclicRate(pitch,p,cyclicResp,manual);
        roll=c.onGround()?0:cyclicRate(roll,r,cyclicResp,manual);
        return new FlightController.Frame(collective,yaw,pitch,roll,hover?"HOVER":recovering?"LEVEL":"MANUAL");
    }
}

package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.AerobaticsClient;
import net.minecraft.client.Minecraft;

final class HeliCheck {
    private static double ground, hold;
    private static final boolean FEEL = "heli_feel".equals(System.getProperty("lab.profile"));
    private static final boolean RESCUE = "heli_rescue".equals(System.getProperty("lab.profile"));
    private static final boolean ROLL = RESCUE || "heli_roll".equals(System.getProperty("lab.profile"));
    private static int released;
    private static boolean inverted;
    static boolean step(Minecraft mc,int t) {
        if (ROLL && t==0) mc.player.connection.sendCommand("tp @s 0 180 0 0 0");
        if(t==(ROLL ? 10 : 0)) {
            AerobaticsClient.settings().heliEnabled=true;
            AerobaticsClient.settings().heliPitch=.29;
            AerobaticsClient.settings().heliRoll=.27;
            if (FEEL) {
                AerobaticsClient.settings().heliPitch=.15;
                AerobaticsClient.settings().heliRoll=.17;
            }
            mc.player.connection.sendCommand("flymetothemcoo proxy def aerobatics:helicopter");
            mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
        }
        if(t<40) return false;
        var p=FlyMeApi.currentVehicleAttitude().orElseThrow();
        var r=FlyMeApi.currentRotorStatus().orElseThrow();
        if(t==40) ground=p.y();
        var keys=AerobaticsClient.heliBindings();
        keys[0].setDown(t>=45 && t<85);
        keys[4].setDown(t==130 || t==131);
        keys[3].setDown(t>=165 && t<178);
        if(t%10==0) System.out.println("[LAB] heli "+t+" y="+p.y()+" col="+r.collective()+" rpm="+r.rotorRpm()+" yaw="+p.yaw());
        if (ROLL) {
            keys[0].setDown(t<100);
            keys[3].setDown(false);
            keys[4].setDown(false);
            if (t<130) return false;
            if (p.onGround() || t>510) throw new AssertionError("failed airborne recovery");
            if (released==0 && Math.abs(p.roll())<(RESCUE ? 145 : 128)) AerobaticsClient.capture(24,0);
            else if (released==0) released=t;
            if (RESCUE) keys[6].setDown(released>0 && t-released==3);
            if (t%10==0 || t==released) System.out.println("[LAB] roll t="+t+" bank="+p.roll()+" y="+p.y());
            if (p.roll() < -150) inverted=true;
            if (RESCUE && released>0 && t-released>=250) {
                double speed=20*Math.hypot(p.velocityX(),p.velocityZ());
                System.out.println("[LAB] rescue speed="+speed+" vy="+20*p.velocityY()+" bank="+p.roll()+" pitch="+p.pitch());
                if (Math.abs(p.roll())>1 || Math.abs(p.pitch())>1 || speed>.45 || Math.abs(p.velocityY())>.02)
                    throw new AssertionError("rescue did not stabilize");
                return true;
            }
            if (!RESCUE && released>0 && t-released>=155) {
                if (!inverted || Math.abs(p.roll())>2) throw new AssertionError("incomplete roll "+p.roll());
                return true;
            }
            return false;
        }
        if(t==120) {
            if(p.onGround() || p.y()<ground+2 || r.collective()<.98f) throw new AssertionError("no launch/hold");
            Probe.shot(mc);
        }
        if (FEEL && t>=155) {
            keys[3].setDown(false);
            keys[4].setDown(t==180 || t==181);
            if (t>=195 && t<207) AerobaticsClient.capture(6,-9);
            if (t>=207 && (t-207)%10==0) {
                double speed=20*Math.hypot(p.velocityX(),p.velocityZ());
                System.out.printf(java.util.Locale.ROOT,"[LAB] coast %d pitch=%.2f roll=%.2f speed=%.2f y=%.2f%n",
                        t-207,p.pitch(),p.roll(),speed,p.y());
            }
            if (t==217 && (p.pitch()<8 || p.roll()<5)) throw new AssertionError("missing cyclic input");
            if (t==287 && (Math.abs(p.pitch())>1 || Math.abs(p.roll())>1 || p.onGround()
                    || 20*Math.hypot(p.velocityX(),p.velocityZ())<.1))
                throw new AssertionError("expected level flight with residual momentum");
            return t>=287;
        }
        if(t==170) hold=p.y();
        if(t==180) AerobaticsClient.capture(1,-1);
        if(t==215) {
            if(Math.abs(p.y()-hold)>.55 || p.onGround()) throw new AssertionError("unstable hover");
            Probe.shot(mc);
        }
        if(t==225) dev.mcoo.aerobatics.ui.AerobaticsScreen.open();
        if(t==238) Probe.shot(mc);
        if(t==245) mc.gui.setScreen(null);
        if(t>=255 && t<261) AerobaticsClient.capture(18,-12);
        if(t==270) {
            System.out.println("[LAB] mouse pitch="+p.pitch()+" roll="+p.roll());
            if(p.pitch()<2 || p.roll()<2) throw new AssertionError("mouse cyclic direction");
        }
        keys[6].setDown(t>=270 && t<276);
        if(t>=280 && t%10==0) System.out.println("[LAB] settle t="+t+" pitch="+p.pitch()+" roll="+p.roll()+" speed="+20*Math.hypot(p.velocityX(),p.velocityZ()));
        if(t==320 && (Math.abs(p.pitch())>3 || Math.abs(p.roll())>3 || 20*Math.hypot(p.velocityX(),p.velocityZ())>1))
            throw new AssertionError("recovery did not brake");
        if(t==380 && (Math.abs(p.pitch())>1 || Math.abs(p.roll())>1 || Math.abs(r.collective()-.75)>.04
                || Math.abs(p.velocityY())>.02 || 20*Math.hypot(p.velocityX(),p.velocityZ())>.45))
            throw new AssertionError("recovery to hover");
        if(t==380 || t==381) keys[4].setDown(true);
        if(t>=385) keys[1].setDown(t<397);
        if(t==412) {
            if(r.collective()>.45 || p.y()>=hold) throw new AssertionError("descent");
            Probe.shot(mc);
        }
        if(t>=415) keys[4].setDown(t<418);
        if(t==475 && (p.onGround() || Math.abs(r.collective()-.75)>.035)) throw new AssertionError("hover recovery");
        return t>=475;
    }
}

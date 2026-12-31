package dev.mcoo.aerobatics.control;

import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.input.PilotAxes;

public final class RoadControlTest {
    public static void main(String[] args) {
        poweredSpinRpm();
        for (int sign : new int[]{-1,1}) {
            for (boolean assist : new boolean[]{true,false}) countersteer(sign, assist);
        }
        var score=new DriftScore();
        for(int i=0;i<40;i++) score.tick(true,true,80,40);
        assert score.chain()==160 && score.multiplier()==1.5f;
        for(int i=0;i<59;i++) score.tick(true,true,80,80);
        assert score.chain()==160 && score.grace()==1;
        score.tick(true,true,80,-40);
        assert score.chain()==166 && score.grace()==60;
        for(int i=0;i<60;i++) score.tick(true,false,80,-40);
        assert score.total()==166 && score.award()==166 && score.chain()==0;
        score.tick(true,true,90,40);
        score.breakChain();
        assert score.chain()==0 && score.total()==166 && score.grace()==0 && score.award()==0;
        var slide = new SlideMonitor();
        assert slide.update(true,false,3,1,80)==SlideMonitor.State.NORMAL;
        assert slide.update(true,false,20,10,60)==SlideMonitor.State.LIMIT;
        assert slide.update(true,false,19,11,48)==SlideMonitor.State.LIMIT;
        assert slide.update(true,false,18,15,42)==SlideMonitor.State.NORMAL;
        assert slide.update(true,false,20,9,63)==SlideMonitor.State.LIMIT;
        assert slide.update(true,false,19,2,82)==SlideMonitor.State.SPIN;
        assert slide.update(true,false,12,-11,15)==SlideMonitor.State.SPIN;
        assert slide.update(true,false,.5f,0,2)==SlideMonitor.State.NORMAL;
        assert slide.update(true,true,10,-9,70)==SlideMonitor.State.NORMAL;
        assert slide.update(false,false,20,2,80)==SlideMonitor.State.NORMAL;
        assert slide.update(true,false,20,9,63,false)==SlideMonitor.State.LIMIT;
        assert slide.update(true,false,19,2,82,false)==SlideMonitor.State.LIMIT;
        assert slide.update(true,false,19,-3,22,true)==SlideMonitor.State.SPIN;
        assert slide.update(true,false,15,-2,22,false)==SlideMonitor.State.NORMAL;
        for(int i=0;i<400;i++) score.tick(true,true,80,35);
        assert score.multiplier()==5;
        score.reset();
        assert score.total()==0 && score.chain()==0;
        var s=new Settings();
        var road=new RoadControl();
        assert road.footBrake(true, 20) == .25f;
        assert road.footBrake(true, 20) == .5f;
        assert road.footBrake(true, 20) == .75f;
        assert road.footBrake(true, 20) == 1;
        assert road.footBrake(false, 20) == 0;
        assert road.footBrake(true, -8) == .25f;
        road.reset();
        assert road.footBrake(true, 12) == .25f;
        assert road.footBrake(true, 0) == 1;
        road.reset();
        s.roadAbs=s.roadTcs=s.roadEsc=true;
        road.step(s,"STREET",30,12,30,true,1,1,0,false,false,false,.8f,1);
        assert road.abs && road.tcs && road.esc && road.counter;
        assert road.gas<.2 && road.pressure<.8 && road.steering>0;
        s.counterAssist=s.roadEsc=false;
        road.step(s,"STREET",30,12,30,true,1,1,.34f,false,false,false,-1,-1);
        assert road.gas==1 && road.pressure==1 && road.steering==.34f;
        road.step(s,"STREET",30,12,30,true,1,0,0,true,false,false,1,1);
        assert road.gas==1 && !road.tcs;
        road.step(s,"STREET",30,-6,0,true,1,0,0,false,false,false,1,0,false);
        assert !road.tcs : "normal reversing";
        road.step(s,"STREET",30,-6,0,true,1,0,0,false,false,false,1,0,true);
        assert road.tcs && road.gas < 1 : "forward wheelspin during backwards slide";
        road.reset();
        s.roadTcs=false;
        for (int t=0;t<90;t++) {
            road.step(s,"STREET",28,t*.3f,0,true,1,0,0,false,false,false,.8f,0,true);
            assert road.gas==1 && !road.limiting : "automatic shift interrupted wheelspin";
        }
        assert road.gear()>1;
        s.roadTcs=true;
        road.reset();
        road.step(s,"STREET",28,28,0,true,1,0,0,false,false,false,-1,-1);
        assert road.gear()==6;
        road.step(s,"STREET",28,17,0,true,1,0,0,false,false,false,-1,-1);
        assert road.gear()==5 && road.gas==1 : "automatic downshift cut throttle";
        road.reset();
        s.manualGears=true;
        for(int tick=0;tick<20;tick++) road.step(s,"STREET",30,4,0,true,1,0,0,false,true,false,0,0);
        assert road.gear()==2 && road.gas==1;
        road.step(s,"STREET",30,14,0,true,1,0,0,false,false,true,0,0);
        assert road.gear()==2 && road.limiting && road.gas==0;
        road.reset();
        s.manualGears=false;
        for(int tick=0;tick<200;tick++) road.step(s,"FORMULA",50,tick*.25f,0,true,1,0,0,false,false,false,0,0);
        assert road.gear()==8;
        s.manualGears=true;
        road.step(s,"FORMULA",50,2,0,true,0,0,0,false,false,false,0,0);
        assert road.gear()==1;
        assert RoadControl.stick(.08f,0,20,32)==0;
        assert RoadControl.stick(1,0,20,32)==1;
        assert RoadControl.stick(.4f,0,30,32)>RoadControl.stick(.4f,0,0,32);
        recoveryDownshift();
        System.out.println("Road assists, missing telemetry, manual shift protection, AT and steering passed");
    }

    private static void recoveryDownshift() {
        var cfg = new Settings();
        cfg.roadTcs = false;
        var road = new RoadControl();
        road.step(cfg,"RACE",55,55,0,true,1,0,0,false,false,false,0,0,false);
        assert road.gear()==6;
        for (int t=0; t<60; t++) {
            road.step(cfg,"RACE",55,0,8,45,true,1,0,0,false,false,false,.3f,1,true,true);
            assert road.gas > .9f : "recovery downshift must not cut throttle";
        }
        assert road.gear()==1 : "spun car must step down from a stale high gear";
        road.reset();
        road.step(cfg,"RACE",55,55,0,true,1,0,0,false,false,false,0,0,false);
        for (int t=0; t<60; t++)
            road.step(cfg,"RACE",55,0,8,45,true,1,0,0,false,false,false,.3f,0,false,true);
        assert road.gear()==1 : "low-speed drift must also leave a stale high gear";
    }

    private static void poweredSpinRpm() {
        var cfg=new Settings();
        cfg.roadTcs=cfg.roadEsc=cfg.counterAssist=cfg.manualGears=false;
        var road=new RoadControl();
        road.step(cfg,"STREET",28,28,0,true,1,0,0,false,false,false,0,0);
        assert road.gear()==6;
        road.step(cfg,"STREET",28,4,75,true,1,0,-1,true,false,false,0,1);
        assert road.rpm==7000 && road.gear()==6;
        float angle=0;
        for (int i=0;i<60;i++) {
            // Accumulated wheel angle at 20 m/s with alternating interpolation intervals.
            angle+=(float)Math.toDegrees((i%2==0 ? .667 : 1.333)/.48);
            road.sampleWheels(angle,.48f);
            float v=i<20 ? -10 : i<40 ? 0 : .1f;
            road.step(cfg,"STREET",28,v,0,true,1,0,-1,false,false,false,1,0,true);
            assert road.gear()==6 && road.gas==1 && !road.limiting;
            if (i>=12) assert Math.abs(road.rpm-5000)<=2 : road.rpm;
        }
        cfg.roadTcs=true;
        for(int i=0;i<12;i++) road.step(cfg,"STREET",28,0,0,true,1,0,0,false,false,false,1,0,true);
        assert road.tcs && road.rpm<2500;
        for(int i=0;i<20;i++) road.step(cfg,"STREET",28,0,0,true,0,0,0,false,false,false,0,0,false);
        assert road.rpm==900 && road.gear()==1;
        road.reset();
        road.step(cfg,"STREET",28,0,0,true,1,0,0,false,false,false,-1,-1);
        assert road.rpm==900 && road.gear()==1;
    }

    private static void countersteer(int sign, boolean assist) {
        var cfg = new Settings();
        cfg.counterAssist = assist;
        float slip = 25 * sign;
        float key = -sign;
        for (int t=0; t<2; t++) {
            key = PilotAxes.roadSteer(key, sign > 0, sign < 0, slip);
            assert key * sign <= 0 : "tap crossed centre";
        }
        assert key == 0;
        assert PilotAxes.roadSteer(key, false, false, slip) == 0;
        var car = new RoadControl();
        car.step(cfg,"STREET",30,18,0,true,1,0,-sign,false,false,false,-1,-1);
        for (int t=0; t<8; t++) {
            car.step(cfg,"STREET",30,18,slip,true,1,0,sign,false,false,false,-1,-1);
            if (t<2) assert car.steering*sign <= 0 : "stick snapped through centre";
            if (t==2) assert Math.abs(car.steering) <= .23f;
        }
        assert car.steering == sign : "sustained request must reach full lock";
        car.reset();
        assert car.steering == 0;
        car.step(cfg,"STREET",30,18,0,true,1,0,sign,false,false,false,-1,-1);
        assert car.steering == sign : "straight driving must remain responsive";
    }
}

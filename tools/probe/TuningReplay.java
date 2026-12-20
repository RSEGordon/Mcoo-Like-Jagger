package dev.flymetothemcoo.adapter262.definition;

import com.google.gson.JsonParser;
import dev.flymetothemcoo.core.VehicleInput;
import dev.flymetothemcoo.core.VehicleType;
import dev.flymetothemcoo.core.physics.*;
import java.util.Locale;
import java.util.zip.ZipFile;
import java.io.InputStreamReader;

/** Offline 20 Hz comparison against the FlyMe core and the pack's actual ground section. */
public class TuningReplay {
    static GroundPhysicsConfig base;
    static GroundPhysicsSolver car(float[] a,double speed) {
        var v=new GroundPhysicsSolver(base,0,64,0,0);
        v.restore(new VehiclePhysicsState(0,64,0,0,0,speed/20,0,0,0,1,1,0,100,100,100,100,true,true,false,0,0,0));
        v.setTuning(a[0],a[1],a[2],a[3],a[4]);
        return v;
    }
    static void drive(GroundPhysicsSolver v,int tick,float gas,float steer,boolean hand,boolean brake){
        v.step(new VehiclePhysicsInput(new VehicleInput(tick,gas,steer,0,brake,hand),true,false,false,64,false,0,null,true,true,brake?1:0));
    }
    static void run(String name,float... a){
        var v=car(a,0);
        var b=car(a,22);
        for(int i=0;i<100;i++) drive(b,i,0,0,false,true);
        double yaw=0, before=0, peak=0,roll=0;
        for(int i=0;i<240;i++) {
            float steer=i<140?0:i<165?-.35f:i<191?-1:i<205?.65f:0;
            boolean hand=i>=165 && i<171;
            drive(v,i,1,steer,hand,false);
            var s=v.groundState();
            yaw+=Math.IEEEremainder(v.yaw()-before,360);before=v.yaw();
            peak=Math.max(peak,Math.abs(s.driftAngleDeg()));roll=Math.max(roll,Math.abs(s.bodyRollDynDeg()));
            System.out.printf(Locale.ROOT,"%s,%d,1,%.2f,%b,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f,%.4f%n",name,i+1,steer,hand,v.x(),v.z(),s.speedMps(),yaw,s.driftAngleDeg(),s.bodyRollDynDeg(),peak,roll,b.z());
        }
    }
    public static void main(String[] args) throws Exception {
        try(var z=new ZipFile(args[0])) {
            var manifest=JsonParser.parseReader(new InputStreamReader(z.getInputStream(z.getEntry("manifest.json")))).getAsJsonObject();
            var root=JsonParser.parseReader(new InputStreamReader(z.getInputStream(z.getEntry(manifest.get("entry").getAsString())))).getAsJsonObject();
            base=GroundSectionReader.read(root,VehicleType.GROUND,new DefinitionJsonSupport.UnknownKeys());
        }
        System.out.println("preset,tick,gas,steer,hand,x,z,speed,yaw,slip,roll,peakSlip,peakRoll,brake22");
        run("Stock",0,0,0,0,0);
        run("Drift",-.35f,.85f,.65f,.35f,.55f);
        run("Race",.45f,-.8f,-.6f,.75f,-.3f);
        run("Offroad",-.55f,-.25f,-.2f,-.85f,.2f);
    }
}

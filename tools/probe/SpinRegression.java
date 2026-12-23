package dev.flymetothemcoo.core.physics;

/** Hold a constant entry speed to isolate the tyre model from engine tuning. */
public final class SpinRegression {
    private static DriftDynamics turn(double speed, boolean enabled, boolean catchSlide) {
        var c = GroundPhysicsConfig.defaultsFor(GroundProfile.STREET);
        var d = new DriftDynamics();
        double x = speed, y = 0;
        boolean caught = false;
        for (int t=0; t<80 && !d.spinning; t++) {
            if (catchSlide && y > .7*speed) caught = true;
            d.step(c,x,y,caught ? 0 : -40,caught ? 0 : 1,!caught,1,1,.85,0,1,false,enabled);
            double factor = speed / Math.hypot(d.forward,d.side);
            x = d.forward * factor;
            y = d.side * factor;
        }
        return d;
    }

    public static void main(String[] args) {
        var gravel = new GroundTerrainSample(.6f,true,0,0,0,0,false,.72f,.72f,1);
        var sand = new GroundTerrainSample(.6f,true,0,0,0,0,false,.64f,.64f,1.5f);
        var half = new GroundTerrainSample(.6f,true,0,0,0,0,false,.72f,1,.5f);
        assert GroundTerrainSample.flat(0).speedScale(28,TireType.ROAD)==1;
        assert GroundTerrainSample.singlePoint(.98f,0,false).speedScale(28,TireType.ROAD)==1;
        assert gravel.speedScale(0,TireType.ROAD)==1;
        double full = gravel.speedScale(20,TireType.ROAD);
        assert full > 0 && full < 1 && sand.speedScale(20,TireType.ROAD) < full;
        assert gravel.speedScale(20,TireType.OFFROAD) > full;
        assert Math.abs(half.speedScale(20,TireType.ROAD) - (1+full)/2) < 1e-9;
        assert 28 * (1-gravel.speedScale(28,TireType.ROAD)) <= .951;
        for (double speed : new double[]{.5,1,3,5,7.9}) assert !turn(speed,true,false).spinning;
        assert !turn(20,false,false).spinning;
        assert !turn(20,true,true).spinning;
        var d = turn(20,true,false);
        assert d.spinning;
        double speed = Math.hypot(d.forward,d.side);
        for (int i=0; i<100 && d.spinning; i++) {
            double angle = Math.atan2(d.side,d.forward);
            d.coastSpin(d.forward,d.side,1,0);
            double next = Math.hypot(d.forward,d.side);
            assert next < speed;
            if (d.spinning) assert Math.abs(Math.IEEEremainder(Math.atan2(d.side,d.forward) - angle
                    - Math.toRadians(d.rate*.05),2*Math.PI)) < 1e-8;
            speed = next;
        }
        assert !d.spinning && d.rate == 0 && speed == 0;
        System.out.println("Spin regression passed: low speed, opt-out, lift, world momentum and stop");
    }
}

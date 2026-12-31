package dev.mcoo.aerobatics.control;

public final class RoadGripSimulationTest {
    public static void main(String[] args) {
        var sim = new RoadGripSimulation();
        var straight = new RoadGripSimulation.Input(20, 20, 0, 0, 2.4f,
                0, 0, 0, 0, false, false, true, false, .05f);
        RoadGripSimulation.Estimate e = null;
        for (int i = 0; i < 40; i++) e = sim.step(straight);
        assert e.frontDemand() < .1f && e.rearDemand() < .1f;
        assert e.frontReserve() > .9f && e.rearReserve() > .9f;
        assert e.recovery() > .8f : e.recovery();

        sim.reset();
        var sideways = new RoadGripSimulation.Input(10, 10, 15, 0, 2.4f,
                0, .35f, 0, .05f, false, true, true, false, .05f);
        for (int i = 0; i < 20; i++) e = sim.step(sideways);
        assert e.rearSliding();
        assert e.rearDemand() > .8f : e.rearDemand();
        assert e.rearReserve() < e.frontReserve();

        var spinning = new RoadGripSimulation.Input(-1, 6, 70, 35, 2.4f,
                .05f, .22f, 0, .1f, true, false, true, false, .05f);
        for (int i = 0; i < 30; i++) e = sim.step(spinning);
        assert e.recovery() > .7f : e.recovery();
        var stillSliding = new RoadGripSimulation.Input(-1, 5, 65, 30, 2.4f,
                .05f, .28f, 0, .12f, false, true, true, false, .05f);
        for (int i = 0; i < 8; i++) e = sim.step(stillSliding);
        assert e.rearSliding();
        assert e.recovery() > .2f : e.recovery();
        e = sim.step(new RoadGripSimulation.Input(-1, 5, 65, 30, 2.4f,
                .05f, .28f, 0, .12f, true, true, true, true, .05f));
        assert e.recovery() < .8f : e.recovery();
        System.out.println("Road grip simulation passed");
    }
}

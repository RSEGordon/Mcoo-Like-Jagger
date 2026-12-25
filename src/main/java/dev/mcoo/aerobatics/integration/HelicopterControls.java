package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.AdvancedVehicleInputSink;
import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.HeliPilot;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.input.VehicleBindings;

final class HelicopterControls {
    private final HeliPilot helicopter = new HeliPilot();
    private final VehicleBindings.Heli heli;
    private final Settings settings;
    record HeliPad(float lever,float pedals,float pitch,float roll,float lookX,float lookY,boolean hover,boolean fine,boolean level) {}
    static java.util.function.Supplier<HeliPad> heliSource = () -> null;

    HelicopterControls(Settings settings, VehicleBindings.Heli heli) {
        this.settings = settings;
        this.heli = heli;
    }

    void hold(AdvancedVehicleInputSink axes) {
        axes.setCollectiveAxes(helicopter.collective(), 0, 0, 0);
    }

    String sample(FlightFrame frame) {
        var ctx = frame.context();
        var caps = frame.capabilities();
        var axes = frame.axes();
        boolean observing = frame.observing();
        double dx = frame.dx(), dy = frame.dy();
        var pad=heliSource.get();
        float lever=Boolean.compare(heli.raise.isDown(),heli.lower.isDown());
        float pedals=Boolean.compare(heli.right.isDown(),heli.left.isDown());
        if (pad!=null) {
            if(lever==0) lever=pad.lever();
            if(pedals==0) pedals=pad.pedals();
        }
        var status=FlyMeApi.rotorStatus(ctx.instanceId()).orElse(null);
        var params=FlyMeApi.currentVehicleFlightParams().orElse(null);
        double agl=params!=null && ctx.instanceId().equals(params.instanceId()) ? params.agl() : Double.NaN;
        if (observing) helicopter.clearMouse();
        var f=helicopter.sample(ctx,caps,status,settings,lever,pedals,
                pad==null?0:PadInput.shape(pad.pitch(),settings.stickCurve),pad==null?0:PadInput.shape(pad.roll(),settings.stickCurve),
                observing?0:dx,observing?0:dy,heli.hover.isDown() || pad!=null && pad.hover(),
                heli.level.isDown() || pad!=null && pad.level(),heli.fine.isDown() || pad!=null && pad.fine(),agl);
        frame.camera().setRotorLook(observing ? frame.lookYaw() : pad==null ? 0 : pad.lookX()*145,
                observing ? frame.lookPitch() : pad==null ? 0 : -pad.lookY()*65);
        axes.setCollectiveAxes(f.throttle(),f.yaw(),f.pitch(),f.roll());
        return f.status();
    }

    void reset() { helicopter.reset(); }
}

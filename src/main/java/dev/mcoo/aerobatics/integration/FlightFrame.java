package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.AdvancedVehicleInputSink;
import dev.flymetothemcoo.api.CameraOverrideHandle;
import dev.flymetothemcoo.api.FlightControlCapabilities;
import dev.flymetothemcoo.api.FlightSimContext;

/** Input and view sampled once for this tick, shared by the three flight modes. */
record FlightFrame(FlightSimContext context, FlightControlCapabilities capabilities,
                   AdvancedVehicleInputSink axes, CameraOverrideHandle camera,
                   double dx, double dy, boolean observing, float lookYaw, float lookPitch) {}

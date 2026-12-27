package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Optional lab-only observer. Never changes the host's freshness limits or input. */
final class TelemetryTrace {
    private static Method get, tick;
    private static Field received;
    private static int samples, maxAge, stale, lastServer, lastClient;
    private static long lastTime;
    private static boolean unavailable;

    static void sample(Minecraft mc, int t) {
        var vehicle = mc.player.getVehicle();
        var server = mc.getSingleplayerServer();
        if (unavailable || vehicle == null || server == null || vehicle.getFirstPassenger() != mc.player) return;
        try {
            if (get == null) {
                Class<?> registry = Class.forName("dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry");
                get = registry.getMethod("get", Entity.class);
                tick = registry.getMethod("clientTick");
                received = get.getReturnType().getDeclaredField("telemetryTick");
                received.setAccessible(true);
            }
            var state = get.invoke(null, vehicle);
            if (state == null) return;
            int frame = (int) tick.invoke(null), arrival = received.getInt(state);
            if (arrival == 0) return;
            samples++;
            int age = frame - arrival;
            maxAge = Math.max(maxAge, age);
            if (age > 10) stale++;
            if (age >= 7 && age % 2 != 0) {
                System.out.println("[LAB] telemetry gap t=" + t + " age=" + age
                        + " serverTicks=" + (server.getTickCount() - lastServer)
                        + " clientTicks=" + (frame - lastClient)
                        + " elapsedMs=" + (System.nanoTime() - lastTime) / 1_000_000
                        + " pilot=" + (vehicle.getFirstPassenger() == mc.player)
                        + " pose=" + FlyMeApi.currentVehicleAttitude().isPresent());
            }
            if (arrival != lastClient) {
                lastTime = System.nanoTime();
                lastClient = arrival;
                lastServer = server.getTickCount();
            }
        } catch (ReflectiveOperationException error) {
            unavailable = true;
            System.out.println("[LAB] timing unavailable " + error);
        }
    }

    static void report() {
        if (samples != 0) System.out.println("[LAB] telemetry samples=" + samples + " maxAge=" + maxAge + " stale=" + stale);
    }
}

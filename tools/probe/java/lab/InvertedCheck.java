package lab;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.AerobaticsClient;
import java.util.Locale;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/** Real pack, mounted player, keyboard input and unmodified integrated-server ticks. */
final class InvertedCheck {
    private static final boolean BASELINE = Boolean.getBoolean("lab.invertedBaseline");
    private static final double FLOOR = -60;
    private static boolean ship;
    private static double height, width;
    private static int start = -1, bank = -1;
    private static boolean clientBox, shot;
    private static int invertedTicks, contactTick = -1;
    private static volatile double minGap = Double.POSITIVE_INFINITY;
    private static volatile int touched;
    private static volatile boolean cleared;
    private static volatile Throwable failure;

    static void register(boolean spaceship) {
        ship = spaceship;
        width = ship ? 3.9 : 3.6;
        height = ship ? 3.8 : 3.35;
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (failure != null || server.getPlayerList().getPlayers().isEmpty()) return;
            Entity proxy = server.getPlayerList().getPlayers().getFirst().getVehicle();
            if (proxy == null) return;
            try {
                sample(proxy, server.getTickCount());
            } catch (Throwable x) {
                failure = x;
            }
        });
    }

    private static void sample(Entity proxy, int t) throws ReflectiveOperationException {
        double pitch = (float)proxy.getClass().getMethod("flyme$flightPitch").invoke(proxy);
        double roll = (float)proxy.getClass().getMethod("flyme$flightRoll").invoke(proxy);
        double p = Math.toRadians(pitch), r = Math.toRadians(roll);
        double up = Math.cos(r) * Math.cos(p);
        double anchor = proxy.getY() - FLOOR;
        var box = proxy.getBoundingBox();
        double vy = proxy.getDeltaMovement().y;
        double gap = anchor + Math.min(0, up * height)
                - .5 * width * (Math.abs(Math.cos(p) * Math.sin(r)) + Math.abs(Math.sin(p)));
        // In addition to the declared box, track actual highest vertices of the
        // two static meshes, the canopy rail / the beacon on the tail fin.
        double topGap = anchor + up * (ship ? 3.73924 : 4.38735)
                - Math.abs(Math.cos(p) * Math.sin(r)) * (ship ? .4895 : .0429)
                + Math.sin(p) * (ship ? .31322 : 7.3854);
        if (t % 10 == 0 || up < -.9 && anchor < 6)
            System.out.printf(Locale.ROOT,"[LAB] server %d y=%.4f vy=%.4f pitch=%.2f roll=%.2f gap=%.4f topGap=%.4f box=[%.4f,%.4f] ground=%s%n",
                    t, proxy.getY(), vy, pitch, roll, gap, topGap, box.minY, box.maxY, proxy.onGround());
        if (!BASELINE && contactTick >= 0) {
            if (box.minY < FLOOR - .02 || (up < 0 && (gap < -.02 || topGap < -.02)))
                throw new AssertionError("Buried after contact " + box + " gap=" + gap + " topGap=" + topGap);
            if (!cleared && t - contactTick >= 20 && !proxy.onGround() && box.minY > FLOOR + 1
                    && (ship ? up < -.95 && vy > 0 : Math.hypot(proxy.getDeltaMovement().x,
                    proxy.getDeltaMovement().z) > .1)) {
                System.out.println("[LAB] cleared ground after " + (t-contactTick) + " ticks, box gap="
                        + (box.minY-FLOOR) + " vy=" + vy + " roll=" + roll);
                cleared = true;
            }
        }
        if (up > -.95) return;
        invertedTicks++;
        minGap = Math.min(minGap, gap);
        if (invertedTicks > 2 && anchor < 6 && (ship ? Math.abs(vy) < 1e-6 : proxy.onGround())) {
            if (BASELINE) {
                if (gap > -2 || Math.abs(box.minY - proxy.getY()) > .01)
                    throw new AssertionError("Expected upright proxy and buried aircraft on stock FlyMe");
            } else if (minGap < -.02 || topGap < -.02 || Math.min(gap, topGap) > .1
                    || Math.abs(box.getCenter().y - proxy.getY() - up * height * .5) > .01)
                throw new AssertionError("Inverted contact minGap=" + minGap + " server=" + box);
            if (contactTick < 0) contactTick = t;
            touched++;
        }
    }

    static boolean step(Minecraft mc, int t) {
        if (failure != null) throw new AssertionError("server", failure);
        if (t > 1050) throw new AssertionError("inverted contact timeout");
        if (t == 0) {
            var cfg = AerobaticsClient.settings();
            cfg.enabled = cfg.spaceshipEnabled = cfg.shipLevel = true;
            cfg.assist = cfg.shipTether = cfg.shipBank = false;
            AerobaticsClient.changed();
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            mc.player.connection.sendCommand("tp @s 0 -60 0 0 0");
        }
        if (t == 10) mc.player.connection.sendCommand("flymetothemcoo proxy def "
                + (ship ? "t65_starship:t65b" : "skylark_aerobatic:skylark_s1"));
        if (t < 50) return false;
        var pose = FlyMeApi.currentVehicleAttitude().filter(a -> a.localPlayerPiloting()).orElse(null);
        if (pose == null) {
            if (start >= 0 || t > 200) throw new AssertionError("No pilot");
            return false;
        }
        Entity proxy = mc.player.getVehicle();
        var box = proxy.getBoundingBox();
        if (start < 0) {
            if (!pose.onGround() || Math.abs(pose.y()-FLOOR) > .05 || Math.abs(box.getYsize()-height) > .01)
                throw new AssertionError("upright ground contact " + pose + " " + box);
            start = t;
            System.out.println("[LAB] upright pilot " + pose.flightProfile() + " y=" + pose.y() + " box=" + box);
        }
        t -= start;
        if (ship) {
            var keys = AerobaticsClient.controls().ship;
            boolean pullAway = !BASELINE && touched >= 12;
            keys.rise.setDown(t < 55 || (t >= 175 && !pullAway));
            keys.sink.setDown(pullAway);
            keys.bankRight.setDown(t >= 70 && t < 122);
        } else {
            var keys = AerobaticsClient.controls().flight;
            keys.increase.setDown(true);
            if (bank < 0 && pose.y() > FLOOR + 10) bank = t;
            keys.right.setDown(bank >= 0 && t - bank < 26);
            keys.up.setDown(bank >= 0 && t - bank >= 48 && t - bank < 50);
        }
        if (Math.abs(pose.roll()) > 165 && Math.abs(pose.pitch()) < 15) {
            if (!clientBox && (BASELINE ? Math.abs(box.minY - proxy.getY()) < .01
                    : box.getCenter().y < proxy.getY()-1)) {
                System.out.println("[LAB] client inverted t=" + t + " y=" + proxy.getY()
                        + " pitch=" + pose.pitch() + " roll=" + pose.roll() + " box=" + box);
                clientBox = true;
            }
            if (!shot && (ship ? touched >= 5 : pose.y() < FLOOR + 5)) {
                Probe.shot(mc);
                shot = true;
            }
        }
        if (touched < (ship ? 12 : 1) || (!BASELINE && !cleared)) return false;
        if (!clientBox) throw new AssertionError("No matching inverted client box " + box);
        System.out.println("[LAB] " + (BASELINE ? "reproduced stock penetration" : "protected inverted hull")
                + " minGap=" + minGap + " invertedTicks=" + invertedTicks + " touched=" + touched);
        return true;
    }
}

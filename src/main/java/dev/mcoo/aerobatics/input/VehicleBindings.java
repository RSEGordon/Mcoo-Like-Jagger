package dev.mcoo.aerobatics.input;

import static org.lwjgl.glfw.GLFW.*;

import dev.mcoo.aerobatics.AerobaticsClient;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** Named controls for sampling; ordered lists are for menus, priority and replay tools. */
public final class VehicleBindings {
    private final KeyMapping.Category category = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "controls"));

    private KeyMapping register(String action, int code) {
        String id = "key." + AerobaticsClient.MOD_ID + "." + action;
        return KeyMappingHelper.registerKeyMapping(new KeyMapping(id, code, category));
    }

    public final Flight flight = new Flight();

    public final class Flight {
        private Flight() {}

        public final KeyMapping down = register("down", GLFW_KEY_W);
        public final KeyMapping up = register("up", GLFW_KEY_S);
        public final KeyMapping left = register("left", GLFW_KEY_A);
        public final KeyMapping right = register("right", GLFW_KEY_D);
        public final KeyMapping increase = register("increase", GLFW_KEY_SPACE);
        public final KeyMapping decrease = register("decrease", GLFW_KEY_LEFT_SHIFT);
        public final KeyMapping toggle = register("toggle", GLFW_KEY_UNKNOWN);
        public final KeyMapping settings = register("settings", GLFW_KEY_UNKNOWN);
        public final KeyMapping strafeLeft = register("strafe_left", GLFW_KEY_Z);
        public final KeyMapping strafeRight = register("strafe_right", GLFW_KEY_C);
        public final List<KeyMapping> axes = List.of(down, up, left, right, increase, decrease);
        public final List<KeyMapping> basic = List.of(down, up, left, right, increase, decrease, toggle, settings);
        public final List<KeyMapping> all = List.of(
                down, up, left, right, increase, decrease, toggle, settings, strafeLeft, strafeRight);
    }

    public final Ship ship = new Ship();

    public final class Ship {
        private Ship() {}

        public final KeyMapping thrust = register("star_thrust", GLFW_KEY_W);
        public final KeyMapping brake = register("star_brake", GLFW_KEY_S);
        public final KeyMapping bankLeft = register("star_bank_left", GLFW_KEY_A);
        public final KeyMapping bankRight = register("star_bank_right", GLFW_KEY_D);
        public final KeyMapping rise = register("star_rise", GLFW_KEY_SPACE);
        public final KeyMapping sink = register("star_sink", GLFW_KEY_LEFT_CONTROL);
        public final KeyMapping boost = register("star_boost", GLFW_KEY_LEFT_SHIFT);
        public final KeyMapping coast = register("star_coast", GLFW_KEY_C);
        public final KeyMapping translateMode = register("star_translate_mode", GLFW_KEY_Z);
        public final List<KeyMapping> all = List.of(
                thrust, brake, bankLeft, bankRight, rise, sink, boost, translateMode, coast);
    }

    public final Heli heli = new Heli();

    public final class Heli {
        private Heli() {}

        public final KeyMapping raise = register("heli_raise", GLFW_KEY_W);
        public final KeyMapping lower = register("heli_lower", GLFW_KEY_S);
        public final KeyMapping left = register("heli_left", GLFW_KEY_A);
        public final KeyMapping right = register("heli_right", GLFW_KEY_D);
        public final KeyMapping hover = register("heli_hover", GLFW_KEY_SPACE);
        public final KeyMapping fine = register("heli_fine", GLFW_KEY_LEFT_SHIFT);
        public final KeyMapping level = register("heli_level", GLFW_KEY_X);
        public final List<KeyMapping> all = List.of(
                raise, lower, left, right, hover, fine, level);
    }

    public final Ground ground = new Ground();

    public final class Ground {
        private Ground() {}

        public final KeyMapping drive = register("road_drive", GLFW_KEY_W);
        public final KeyMapping reverse = register("road_reverse", GLFW_KEY_S);
        public final KeyMapping steerLeft = register("road_steer_left", GLFW_KEY_A);
        public final KeyMapping steerRight = register("road_steer_right", GLFW_KEY_D);
        public final KeyMapping handbrake = register("road_handbrake", GLFW_KEY_SPACE);
        public final KeyMapping shiftUp = register("road_shift_up", GLFW_KEY_RIGHT_BRACKET);
        public final KeyMapping shiftDown = register("road_shift_down", GLFW_KEY_LEFT_BRACKET);
        // Keep existing Space handbrakes intact. The editor can swap the two keys.
        public final KeyMapping footbrake = register("road_footbrake", GLFW_KEY_LEFT_SHIFT);
        public final List<KeyMapping> all = List.of(
                drive, reverse, steerLeft, steerRight, handbrake, shiftUp, shiftDown, footbrake);
    }
}

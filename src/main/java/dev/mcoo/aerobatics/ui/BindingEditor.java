package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.Fabric26KeybindBridge;
import dev.hiore.components.ComponentContext;
import dev.hiore.components.KeyConflictPolicy;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreKeybind;
import dev.hiore.components.OreLabel;
import dev.hiore.components.platform.IKeybindBridge;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

/** Owns capture, conflict policy and display names for one page. */
final class BindingEditor {
    private final AerobaticsScreen screen;
    private final List<KeyMapping> bindings;
    private final OreKeybind[] keyFields;
    private final boolean heli, ship, road;
    private boolean showingCaptureHint;
    private OreLabel hint;

    BindingEditor(AerobaticsScreen screen, Page page) {
        this.screen = screen;
        var controls = AerobaticsClient.controls();
        bindings = switch (page) {
            case FLIGHT -> controls.flight.all;
            case GROUND -> controls.ground.all;
            case SHIP -> controls.ship.all;
            case HELI -> controls.heli.all;
        };
        heli = page == Page.HELI;
        ship = page == Page.SHIP;
        road = page == Page.GROUND;
        keyFields = new OreKeybind[bindings.size()];
    }

    void tick() {
        int index = capturing();
        if (index >= 0 && !Minecraft.getInstance().isWindowActive()) {
            keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
        }
        if (showingCaptureHint != (capturing() >= 0)) refreshBindings();
    }

    void cancel() {
        int index = capturing();
        if (index >= 0) keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
    }

    void build(ComponentContext context) {
        if (road) {
            screen.button(tr("swap_brakes"), RIGHT, 304, 280, () -> {
                if (capturing() >= 0) return;
                var keys = AerobaticsClient.controls().ground;
                var original = KeyMappingHelper.getBoundKeyOf(keys.handbrake);
                keys.handbrake.setKey(KeyMappingHelper.getBoundKeyOf(keys.footbrake));
                keys.footbrake.setKey(original);
                saveBindings();
            });
        }
        screen.label(tr("bindings"), TypeRole.HEADING, RIGHT, 131, 170);
        screen.button(tr("reset_keys"), 486, 129, 98, () -> {
            for (KeyMapping mapping : bindings) mapping.setKey(mapping.getDefaultKey());
            saveBindings();
        });
        for (int i = 0; i < bindings.size(); i++) {
            var mapping = bindings.get(i);
            int x = RIGHT + 146 * (i % 2), top = 158 + (road ? 35 : ROW) * (i / 2);
            screen.label(name(mapping), TypeRole.BODY, x, top, 134);
            OreKeybind field = new OreKeybind(context, KeyConflictPolicy.WARN);
            keyFields[i] = screen.put(field, x, top + 13, 134, 19);
            field.setOnChanged(code -> {
                mapping.setKey(code == GLFW.GLFW_KEY_DELETE ? InputConstants.UNKNOWN
                        : InputConstants.Type.KEYSYM.getOrCreate(code));
                saveBindings();
            });
        }
    }

    // OreKeybind displays key symbols. Reserve negative codes below UNKNOWN for the
    // native mapping's translated mouse / platform-specific scancode name.
    final class BindingNames implements IKeybindBridge {
        private final Fabric26KeybindBridge keyboard = new Fabric26KeybindBridge();

        @Override public String displayName(int code) {
            if (code == GLFW.GLFW_KEY_UNKNOWN) return tr("unbound");
            if (code < -1) return bindings.get(-code - 2).getTranslatedKeyMessage().getString();
            return keyboard.displayName(code);
        }

        @Override public boolean conflicts(int oldCode, int newCode) {
            return keyboard.conflicts(oldCode, newCode);
        }
    }

    int capturing() {
        for (int i = 0; i < keyFields.length; i++) {
            if (keyFields[i] != null && keyFields[i].isCapturing()) return i;
        }
        return -1;
    }

    private void assignOther(int index, InputConstants.Key key) {
        keyFields[index].keyPressed(GLFW.GLFW_KEY_ESCAPE, 0);
        bindings.get(index).setKey(key);
        saveBindings();
    }

    // Deliver navigation keys to the field before the surrounding scene handles them.
    void bindInput() {
        ScreenKeyboardEvents.allowKeyPress(screen).register((screen, event) -> {
            int index = capturing();
            if (index < 0) return true;
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN) {
                assignOther(index, InputConstants.getKey(event));
            } else {
                keyFields[index].keyPressed(event.key(), event.modifiers());
                if (event.key() == GLFW.GLFW_KEY_ESCAPE) refreshBindings();
            }
            return false;
        });
        ScreenMouseEvents.allowMouseClick(screen).register((screen, event) -> {
            int index = capturing();
            if (index < 0) return true;
            assignOther(index, InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return false;
        });
    }

    private void saveBindings() {
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
        refreshBindings();
    }

    void showHint(OreLabel hint) {
        this.hint = hint;
        refreshBindings();
    }

    private void refreshBindings() {
        String warning = null;
        for (int i = 0; i < bindings.size(); i++) {
            KeyMapping key = bindings.get(i);
            KeyMapping conflict = conflict(key);
            if (conflict != null && warning == null) warning = tr("conflict", name(key), name(conflict));
            var bound = KeyMappingHelper.getBoundKeyOf(key);
            keyFields[i].setKeyCode(bound.getType() == InputConstants.Type.KEYSYM ? bound.getValue() : -2 - i);
            keyFields[i].setConflict(conflict != null);
        }
        String guidance = tr(heli ? "heli_hint" : ship ? "star_hint" : road ? "road_hint" : FabricLoader.getInstance().isModLoaded("controlify") ? "pad_hint" : "hint");
        showingCaptureHint = capturing() >= 0;
        hint.setText(new LiteralText(showingCaptureHint ? tr("listen") : warning == null ? guidance : warning));
    }

    private KeyMapping conflict(KeyMapping key) {
        if (key.isUnbound()) return null;
        var controls = AerobaticsClient.controls();
        var flight = controls.flight;
        var options = Minecraft.getInstance().options;
        for (KeyMapping other : options.keyMappings) {
            if (key == other || !key.same(other)) continue;
            if (heli && key.isDefault() && other.isDefault() && other == options.keyLoadHotbarActivator) continue;
            // Different vehicles can share keys; toggle and settings are global shortcuts.
            if (other.getName().startsWith("key." + AerobaticsClient.MOD_ID + ".")
                    && other != flight.toggle && other != flight.settings && !bindings.contains(other)) continue;
            if ((ship || heli) && key.isDefault() && other.isDefault() && (other.getName().startsWith("key.flymetothemcoo.")
                    || other.getCategory() == KeyMapping.Category.MOVEMENT || other == options.keySaveHotbarActivator)) continue;
            // F3+A, F3+D and F3+S are chords, not single-key bindings.
            if (other.getCategory() == KeyMapping.Category.DEBUG && other != options.keyDebugModifier
                    && other != options.keyDebugOverlay) continue;
            // The default Creative hotbar shortcut is C + a number, not a standalone C action.
            if (key == flight.strafeRight && key.isDefault()
                    && other == options.keySaveHotbarActivator && other.isDefault()) continue;
            // Movement controls intentionally share the defaults for movement and Fly.
            boolean sharedBrake = road && (key == controls.ground.handbrake || key == controls.ground.footbrake)
                    && (key.same(options.keyJump) || key.same(options.keyShift));
            if ((sharedBrake || (flight.axes.contains(key) || road && key != controls.ground.shiftDown) && key.isDefault()) && other.isDefault()
                    && (other.getName().startsWith("key.flymetothemcoo.")
                    || other.getCategory() == KeyMapping.Category.MOVEMENT)) continue;
            if ((key == flight.strafeLeft || key == flight.strafeRight) && key.isDefault() && other.isDefault()
                    && other.getName().equals(key == flight.strafeLeft
                    ? "key.flymetothemcoo.strafe_left" : "key.flymetothemcoo.strafe_right")) continue;
            return other;
        }
        return null;
    }

    private static String name(KeyMapping mapping) {
        return Component.translatable(mapping.getName()).getString();
    }
}

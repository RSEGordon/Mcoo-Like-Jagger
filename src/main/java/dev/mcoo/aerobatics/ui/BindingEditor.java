package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.Fabric26KeybindBridge;
import dev.hiore.components.KeyConflictPolicy;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreKeybind;
import dev.hiore.components.OreLabel;
import dev.hiore.components.platform.IKeybindBridge;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import java.util.List;
import java.util.function.Supplier;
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
    private final List<KeyMapping> bindings;
    private final OreKeybind[] keyFields;
    private final boolean heli, ship, road;
    private boolean showingCaptureHint;
    private OreLabel hint;

    BindingEditor(Page page) {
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

    void build(Panel body, OreLabel hint) {
        this.hint = hint;
        var keyboard = body.card(0, 0, 334, 298);
        keyboard.heading("bindings");
        keyboard.button(tr("reset_keys"), 224, 12, 94, () -> {
            if (capturing() >= 0) return;
            for (KeyMapping mapping : bindings) mapping.setKey(mapping.getDefaultKey());
            saveBindings();
        });
        keyboard.rule(16, 41, 302);
        for (int i = 0; i < bindings.size(); i++) {
            var mapping = bindings.get(i);
            int x = 16 + 156 * (i % 2), top = 52 + 48 * (i / 2);
            keyboard.label(name(mapping), TypeRole.BODY, x, top, 146);
            OreKeybind field = new OreKeybind(keyboard.components(), KeyConflictPolicy.WARN);
            keyFields[i] = keyboard.put(field, x, top + 16, 146, 21);
            field.setOnChanged(code -> {
                mapping.setKey(code == GLFW.GLFW_KEY_DELETE ? InputConstants.UNKNOWN
                        : InputConstants.Type.KEYSYM.getOrCreate(code));
                saveBindings();
            });
        }
        if (road) {
            keyboard.button(tr("swap_brakes"), 16, 255, 302, () -> {
                if (capturing() >= 0) return;
                var keys = AerobaticsClient.controls().ground;
                var original = KeyMappingHelper.getBoundKeyOf(keys.handbrake);
                keys.handbrake.setKey(KeyMappingHelper.getBoundKeyOf(keys.footbrake));
                keys.footbrake.setKey(original);
                saveBindings();
            });
        }
        var pad = body.card(346, 0, 230, 298);
        pad.heading("controller");
        String prefix = road ? "pad_road_" : ship ? "star_pad_" : heli ? "heli_pad_" : "flight_pad_";
        for (int i = 0; i < 6; i++) {
            int top = 44 + i * 33;
            pad.rule(16, top - 4, 198);
            pad.label(tr(prefix + i), TypeRole.BODY, 16, top + 6, 198);
        }
        pad.note(tr(FabricLoader.getInstance().isModLoaded("controlify") ? "pad_hint" : "pad_install"), 16, 251, 198, 3);
        refreshBindings();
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
    static void bindInput(AerobaticsScreen owner, Supplier<BindingEditor> active) {
        // These hooks live as long as the screen. Fetch the editor for the *current* Vue slot.
        ScreenKeyboardEvents.allowKeyPress(owner).register((screen, event) -> {
            var editor = active.get();
            int index = editor.capturing();
            if (index < 0) return true;
            if (event.key() == GLFW.GLFW_KEY_UNKNOWN) {
                editor.assignOther(index, InputConstants.getKey(event));
            } else {
                editor.keyFields[index].keyPressed(event.key(), event.modifiers());
                if (event.key() == GLFW.GLFW_KEY_ESCAPE) editor.refreshBindings();
            }
            return false;
        });
        ScreenMouseEvents.allowMouseClick(owner).register((screen, event) -> {
            var editor = active.get();
            int index = editor.capturing();
            if (index < 0) return true;
            editor.assignOther(index, InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return false;
        });
    }

    private void saveBindings() {
        KeyMapping.resetMapping();
        Minecraft.getInstance().options.save();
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
        String guidance = tr("binding_help");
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

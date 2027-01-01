package dev.mcoo.aerobatics.ui;

import dev.hiore.components.OreLabel;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.integration.GroundProvider;

import java.util.function.Consumer;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

final class GroundPage {
    private final AerobaticsScreen screen;
    private final Settings settings;
    private final boolean available = AerobaticsClient.groundAvailable();
    private final boolean wheels = available && GroundProvider.supportsWheels();

    GroundPage(AerobaticsScreen screen, Settings settings) {
        this.screen = screen;
        this.settings = settings;
    }

    private void quickSetup(int index) {
        settings.roadAbs = index != 2;
        settings.roadTcs = settings.roadEsc = settings.counterAssist = index == 0;
        settings.manualGears = false;
        settings.groundEnabled = true;
        screen.changed();
        screen.rebuild();
    }

    private boolean selected(int index) {
        return settings.groundEnabled && settings.roadAbs == (index != 2)
                && settings.roadTcs == (index == 0) && settings.roadEsc == (index == 0)
                && settings.counterAssist == (index == 0);
    }

    Runnable build(Panel body, OreLabel hint, Section section, String carId) {
        updateText(hint, !available ? tr("road_old") : carId == null ? tr("road_defaults")
                : tr("road_car", carId.substring(0, Math.min(8, carId.length()))));
        var left = body.card(0, 0, 316, 298);
        if (section == Section.AIDS) return aids(left, body);
        left.heading("quick_choose");
        for (int i = 0; i < 3; i++) {
            int choice = i, y = 43 + i * 68;
            left.rule(16, y, 284);
            var button = left.button(tr("drive_" + i), 16, y + 21, 74, () -> quickSetup(choice));
            if (selected(i)) button.setVariant(ButtonVariant.PRIMARY);
            button.setEnabled(available);
            left.note(tr((!wheels && i < 2 ? "drive_basic_" : "drive_desc_") + i), 104, y + 16, 196, 4);
        }
        left.rule(16, 247, 284);
        left.note(tr("road_edit"), 16, 260, 284, 3);
        var right = body.card(328, 0, 248, 298);
        right.heading("drive_settings");
        right.toggle(tr("manual"), 16, 46, 216, settings.manualGears, on -> {
            settings.manualGears = on;
            screen.changed();
        });
        right.note(tr("shift_help"), 16, 75, 216, 5);
        right.rule(16, 138, 216);
        if (AerobaticsClient.serverEditor()) {
            right.toggle(tr("linked_editor"), 16, 150, 216, settings.linkedEditor, on -> {
                settings.linkedEditor = on;
                screen.changed();
            });
            right.note(tr("editor_help"), 16, 179, 216, 4);
        } else {
            right.label(tr("road_guide"), TypeRole.BODY, 16, 155, 216);
            right.note(tr("road_drift"), 16, 179, 216, 4);
        }
        right.rule(16, 232, 216);
        right.note(tr(!available ? "road_old" : settings.groundEnabled ? "road_ready" : "road_off"), 16, 249, 216, 3)
                .setColorOverride(settings.groundEnabled && available ? ColorRole.TOAST_SUCCESS_ACCENT : ColorRole.TEXT_SECONDARY);
        return () -> {};
    }

    private Runnable aids(Panel left, Panel body) {
        left.heading("aids");
        option(left, "abs", 40, settings.roadAbs, v -> settings.roadAbs = v, wheels);
        option(left, "tcs", 93, settings.roadTcs, v -> settings.roadTcs = v, wheels);
        option(left, "esc", 146, settings.roadEsc, v -> settings.roadEsc = v, available);
        option(left, "counter", 199, settings.counterAssist, v -> settings.counterAssist = v, available);
        var connection = left.note("", 16, 258, 284, 3);
        var steering = new Tuning(screen, body.card(328, 0, 248, 98), "steering", "reset_tuning", 42);
        var plot = new ResponsePlot(body.card(328, 110, 248, 188), ResponseCurve.ROAD, () -> settings.groundCurve);
        steering.curve("road_curve", settings.groundCurve, 0, v -> settings.groundCurve = v, plot);
        return () -> {
            boolean live = wheels && GroundProvider.wheelsAvailable();
            connection.setColorOverride(live ? ColorRole.TOAST_SUCCESS_ACCENT : ColorRole.TEXT_SECONDARY);
            updateText(connection, tr(!wheels ? "no_wheels" : live ? "wheels_on" : "wheels_wait"));
        };
    }

    private void option(Panel card, String key, int y, boolean value, Consumer<Boolean> setter, boolean enabled) {
        card.toggle(tr(key), 16, y, 284, value, on -> {
            setter.accept(on);
            screen.changed();
        }).setEnabled(enabled);
        card.note(tr(key + "_help"), 16, y + 24, 284, 2);
        card.rule(16, y + 48, 284);
    }
}

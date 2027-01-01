package dev.mcoo.aerobatics.ui;

import dev.hiore.components.OreButton;
import dev.hiore.components.OreSlider;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.tr;

/** A reset affects only the sliders in this group. */
final class Tuning {
    private final AerobaticsScreen screen;
    private final Panel card;
    private final List<Runnable> resets = new ArrayList<>();
    private final int first, pitch;
    final OreButton reset;

    Tuning(AerobaticsScreen screen, Panel card, String title, String resetLabel, int pitch) {
        this.screen = screen;
        this.card = card;
        this.pitch = pitch;
        first = 52;
        card.heading(title);
        reset = card.button(tr(resetLabel), card.width - 108, 12, 92, () -> {
            resets.forEach(Runnable::run);
            screen.changed();
        });
        card.rule(16, 41, card.width - 32);
    }

    OreSlider add(String title, double value, double fallback, double min, double max,
                  String format, DoubleConsumer update) {
        return add(title, value, fallback, min, max, format, update, null);
    }

    void curve(String title, double value, double fallback, DoubleConsumer update, ResponsePlot plot) {
        add(title, value, fallback, -1, 1, "%+.2f", update, plot::bind);
    }

    private OreSlider add(String title, double value, double fallback, double min, double max,
                          String format, DoubleConsumer update, Consumer<DoubleConsumer> bind) {
        return card.slider(title, value, fallback, min, max, format, v -> {
            update.accept(v);
            screen.scheduleSave();
        }, 16, first + pitch * resets.size(), card.width - 32, resets, bind);
    }
}

package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconRegistry;
import dev.hiore.components.OreIcon;
import dev.hiore.components.OreWidget;
import dev.hiore.components.TextAlign;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import net.fabricmc.loader.api.FabricLoader;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.tr;

/** Read-only contents shared by the HUD window and the classic panel. */
final class AboutPage {
    private AboutPage() {}

    static void build(Panel panel, String version) {
        var context = panel.components();
        int brandX = (panel.width - 52 - 12 - 151) / 2;
        panel.put(new OreIcon(context, HiOreHub.LOGO, 52, ColorRole.TEXT_PRIMARY),
                brandX, 12, 52, 52);
        panel.put(new OreWidget(context) {
            @Override public void renderBackground(IRenderContext g) {
                g.submitSvg(IconRegistry.getSvg(HiOreHub.WORDMARK), bounds(), color(ColorRole.TEXT_PRIMARY));
            }
        }, brandX + 64, 28, 151, 20);
        panel.label("Mcoo Like Jagger   v" + version, TypeRole.HEADING,
                8, 73, panel.width - 16, 1, TextAlign.CENTER);

        panel.rule(26, 107, panel.width - 52);
        component(panel, 123, "Minecraft", "minecraft");
        component(panel, 146, "Fabric Loader", "fabricloader");
        component(panel, 169, "Fabric API", "fabric-api");
        component(panel, 192, "Fly Me to the Mcoo", "flymetothemcoo");
        component(panel, 215, "HiOre", "hiore");
        component(panel, 238, "Controlify", "controlify");
        panel.rule(26, 265, panel.width - 52);
        panel.label(tr("about_license"), TypeRole.LABEL, 8, 281, panel.width - 16, 1, TextAlign.CENTER)
                .setColorOverride(ColorRole.TEXT_MUTED);
    }

    private static void component(Panel panel, int y, String name, String id) {
        var mod = FabricLoader.getInstance().getModContainer(id);
        String value = mod.map(m -> m.getMetadata().getVersion().getFriendlyString())
                .orElseGet(() -> tr("not_installed"));
        int middle = panel.width / 2;
        panel.label(name, TypeRole.BODY, 30, y, middle - 36).setColorOverride(ColorRole.TEXT_SECONDARY);
        panel.label(value, TypeRole.BODY, middle, y, panel.width - middle - 30, 1, TextAlign.END)
                .setColorOverride(mod.isPresent() ? ColorRole.TEXT_PRIMARY : ColorRole.TEXT_MUTED);
    }
}

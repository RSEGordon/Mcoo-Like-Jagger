package dev.mcoo.aerobatics.ui;

import dev.hiore.adapter262.HiOreModCatalog;
import dev.hiore.adapter262.HiOreModHubScreen;
import dev.hiore.adapter262.OreFonts;
import dev.hiore.components.IconKey;
import dev.hiore.components.IconRegistry;
import dev.mcoo.aerobatics.AerobaticsClient;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.minecraft.client.gui.screens.Screen;

/** Shared by the mod hub, the switcher and Jagger's own screens. */
public final class HiOreHub {
    public static final IconKey LOGO = IconKey.of(AerobaticsClient.MOD_ID + ":logo");
    public static final IconKey HUB_LOGO = IconKey.of(AerobaticsClient.MOD_ID + ":hub_logo");
    static final IconKey WORDMARK = key("wordmark");
    private HiOreHub() {}

    static void register(Runnable open) {
        // The hub uses the Fabric mod id, the drawer uses the namespaced screen id.
        HiOreModCatalog.registerLauncher(AerobaticsClient.MOD_ID, open);
        try (var svg = HiOreHub.class.getResourceAsStream("/assets/mcoo_like_jagger/mcoo-like-jagger-white.svg")) {
            if (svg == null) throw new IOException("Missing Jagger logo");
            // The drawer and the settings page keep their original margin.
            // Hub cards already provide padding around the 16-unit glyph.
            String mark = new String(svg.readAllBytes(), StandardCharsets.UTF_8)
                    .replace("aria-labelledby=\"title\"", "aria-label=\"Jagger\"");
            IconRegistry.registerSvg(LOGO, mark.replace("viewBox=\"0 0 1024 1024\"", "viewBox=\"144 144 736 736\""));
            IconRegistry.registerSvg(HUB_LOGO, mark.replace("viewBox=\"0 0 1024 1024\"", "viewBox=\"168 168 688 688\""));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot load Jagger logo", e);
        }
        String g = "M4 0H17V3H5L3 5V13H13V10H8V7H17V16H3L0 13V4Z";
        IconRegistry.registerSvg(WORDMARK, "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 121 16'>"
                + "<g transform='matrix(1 0 -.16 1 3 0)' fill='currentColor' fill-rule='evenodd'>"
                + "<path d='M5 0H16V12L12 16H3L0 13V9H4V12L5 13H11L12 12V3H5Z'/>"
                + "<path d='M19 16V4L23 0H36V16H32V11H23V16ZM23 8H32V3H25L23 5Z'/>"
                + "<path transform='translate(39 0)' d='" + g + "'/>"
                + "<path transform='translate(59 0)' d='" + g + "'/>"
                + "<path d='M79 0H96V3H83V6.5H94V9.5H83V13H96V16H79Z'/>"
                + "<path d='M99 16V0H113L116 3V8L113 11L117 16H112L108 11H103V16Z"
                + "M103 8H111L112 7V4L111 3H103Z'/></g></svg>");
        icon("flight", "M12 2Q14 2 14 6V9L22 14V16L14 14V18L17 20V22L12 21L7 22V20L10 18V14L2 16V14L10 9V6Q10 2 12 2Z");
        icon("road", "M4 11L6 6H18L20 11M4 17H20V12L18 11H6L4 12ZM6 17V19M18 17V19M7 14H8M16 14H17");
        icon("ship", "M8 16C9 9 15 3 21 3C21 9 15 15 8 16ZM9 12L4 11L8 7L13 7M12 15L13 20L17 16L17 11M6 16L3 19M8 19L6 21M15 9L15 9.1");
        icon("heli", "M7 4H21M14 4V9M3 8V13M3 11L9 13M9 13L11 9H16Q21 9 21 15H12ZM14 16V19M10 19H20L22 17");
        icon("hub", "M3 3H10V10H3ZM14 3H21V10H14ZM3 14H10V21H3ZM14 14H21V21H14Z");
        icon("switch", "M3 7H20L16 3M21 17H4L8 21");
        icon("close", "M6 6L18 18M6 18L18 6");
        icon("fold", "M4 12H20");
        icon("expand", "M5 19L19 5M6 5H19V18");
        icon("dock", "M19 5L5 19M18 19H5V6");
        icon("keys", "M3 5H21V19H3ZM7 10H8M11 10H12M15 10H16M8 14H16");
        icon("scope", "M3 9V4H9M15 4H21V9M21 15V20H15M9 20H3V15M8 12H16M12 8V16");
        icon("chevron", "M9 6L15 12L9 18");
        icon("tune", "M3 6H8M12 6H21M3 18H12M16 18H21M8 4H12V8H8ZM12 16H16V20H12Z");
        icon("wheel", "M12 3A9 9 0 1 0 12.01 3ZM12 8A4 4 0 1 0 12.01 8Z");
        icon("spring", "M7 2H17M12 2V5L6 8L18 11L6 14L12 17V22M7 22H17");
        icon("power", "M13 2L4 14H11L10 22L20 9H13Z");
    }

    private static void icon(String name, String path) {
        IconRegistry.registerSvg(key(name), "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 24 24'>"
                + "<path d='" + path + "' fill='none' stroke='currentColor' stroke-width='1.8'"
                + " stroke-linecap='round' stroke-linejoin='round'/></svg>");
    }

    static IconKey key(String name) {
        return IconKey.of(AerobaticsClient.MOD_ID + ":tab/" + name);
    }

    static Screen parent(Screen current) {
        // The hub dismisses itself on return, restoring the exact title screen or the game.
        return current instanceof HiOreModHubScreen ? current : null;
    }

    static Runnable useFont() {
        if (OreFonts.isHdFontActive()) return () -> {};
        var previous = OreFonts.snapshot();
        OreFonts.setBodyFamily(OreFonts.Family.HARMONY);
        return () -> OreFonts.restore(previous);
    }
}

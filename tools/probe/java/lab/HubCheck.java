package lab;

import com.mojang.blaze3d.platform.InputConstants;
import dev.hiore.adapter262.HiOreHost;
import dev.hiore.adapter262.HiOreModCatalog;
import dev.hiore.adapter262.HiOreModHubScreen;
import dev.hiore.adapter262.OreFonts;
import dev.hiore.components.*;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.SizeToken;
import dev.hiore.theme.Space;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import dev.mcoo.aerobatics.ui.HiOreHub;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;

import static lab.GarageCheck.click;
import static lab.GarageCheck.field;

/** Public HiOre launch paths, native tree hit testing, and the actual Fabric title screen. */
final class HubCheck {
    private static final String ID = AerobaticsClient.MOD_ID;
    private static TitleScreen title;
    private static OreFonts.Snapshot font;
    private static int ticks;
    private static boolean titleDone;

    static Stream<OreWidget> descendants(OreWidget parent) {
        return parent.children().stream().flatMap(w -> Stream.concat(Stream.of(w), descendants(w)));
    }

    static HiOreHost host(Object screen) throws Exception {
        var host = (HiOreHost)field(screen,"host");
        if (!host.isMounted() || !host.scene().tree().failures().isEmpty())
            throw new AssertionError("unmounted or failed widget " + host.scene().tree().failures());
        return host;
    }

    static <T> List<T> widgets(Object screen, Class<T> type) throws Exception {
        return descendants(host(screen).scene().root()).filter(type::isInstance).map(type::cast).toList();
    }

    static void nav(Object screen, String id) throws Exception {
        var root = host(screen).scene().root();
        for (var item : descendants(root).filter(w -> w.getClass().getSimpleName().equals("NavItem")).toList()) {
            if (!field(item, "id").equals(id)) continue;
            var b = item.bounds();
            if (root.hitTest(b.x()+b.width()/2, b.y()+b.height()/2) != item)
                throw new AssertionError("navigation target obscured " + id + " " + b.x() + "," + b.y());
            click(item,.5f);
            return;
        }
        throw new AssertionError("missing nav item " + id);
    }

    static void shot(Minecraft mc, String name) throws Exception {
        var screen = mc.gui.screen();
        var root = host(screen).scene().root();
        if (screen instanceof AerobaticsScreen) {
            var b = root.bounds();
            for (var w : descendants(root).toList()) {
                if (w.isQuarantined()) throw new AssertionError(w.failure());
                var r = w.bounds();
                if (r.x() < -.1 || r.y() < -.1 || r.right() > b.width()+.1 || r.y()+r.height() > b.height()+.1)
                    throw new AssertionError("overflow "+w+" "+r.x()+","+r.y()+" "+r.width()+"x"+r.height());
                if (w instanceof OreLabel text && text.lines().stream()
                        .anyMatch(l -> l.contains("mcoo_like_jagger.") || l.endsWith("…") && !l.startsWith("正在保存") && !l.startsWith("Saving")))
                    throw new AssertionError("missing or clipped label " + name + " " + text.lines());
            }
            if (widgets(screen,OreIcon.class).stream().noneMatch(icon -> icon.key().equals(HiOreHub.LOGO)))
                throw new AssertionError("missing panel logo");
        }
        System.out.println("[LAB] screenshot " + name);
        Probe.shot(mc);
    }

    private static OreToolCard jaggerCard(Minecraft mc) throws Exception {
        var screen = mc.gui.screen();
        if (!(screen instanceof HiOreModHubScreen)) throw new AssertionError("expected hub, got "+screen);
        var items = HiOreModCatalog.entries().stream().filter(item -> item.id().startsWith(ID)).toList();
        if (items.size()!=1 || !items.getFirst().canOpen()) throw new AssertionError("launcher "+items);
        var cards = widgets(screen,OreToolCard.class);
        if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("clair_de_mcoo")
                && cards.stream().noneMatch(c -> c.toolId().startsWith("clair_de_mcoo")))
            throw new AssertionError("missing Clair entry");
        for (var other : cards) if (!other.toolId().equals(ID)) {
            var glyph = field(other,"glyph");
            if (HiOreHub.LOGO.equals(glyph) || HiOreHub.HUB_LOGO.equals(glyph))
                throw new AssertionError("logo leaked to another tool");
        }
        var card = cards.stream().filter(c -> c.toolId().equals(ID)).findFirst().orElseThrow();
        var lines = ((OreLabel)field(card,"detailLabel")).lines();
        System.out.println("[LAB] card logo=" + field(card,"glyph") + " detail=" + lines);
        if (!HiOreHub.HUB_LOGO.equals(field(card,"glyph")) || HiOreHub.HUB_LOGO.equals(HiOreHub.LOGO)
                || !IconRegistry.isRegistered(HiOreHub.HUB_LOGO) || !IconRegistry.isRegistered(HiOreHub.LOGO))
            throw new AssertionError("wrong hub logo");
        if (lines.size()!=2 || !String.join("",lines).equals(items.getFirst().description()))
            throw new AssertionError("description clipped " + lines);
        return card;
    }

    static void card(Minecraft mc) throws Exception {
        var card = jaggerCard(mc);
        click(card,.5f);
        if (!(mc.gui.screen() instanceof AerobaticsScreen)) throw new AssertionError("open failed");
    }

    private static void checkLayer(Minecraft mc) throws Exception {
        checkTile(jaggerCard(mc));
        shot(mc, "title-hub-"+HiOreModCatalog.hubThemeName());
    }

    private static void checkTile(OreToolCard card) {
        var svg = IconRegistry.getSvg(HiOreHub.HUB_LOGO);
        int white = 0, transparent = 0;
        var pixels = svg.rasterize(128,128,0xff128534);
        int minX = 128, minY = 128, maxX = -1, maxY = -1;
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            if (pixel == 0xffffffff) white++;
            if ((pixel >>> 24) == 0) transparent++;
            if ((pixel >>> 24) >= 128) {
                minX = Math.min(minX, i % 128);
                maxX = Math.max(maxX, i % 128);
                minY = Math.min(minY, i / 128);
                maxY = Math.max(maxY, i / 128);
            }
        }
        if (white < 2000 || transparent < 5000) throw new AssertionError("opaque or tinted artwork");
        if (maxX - minX + 1 < 126 || maxY - minY + 1 < 126)
            throw new AssertionError("extra margin inside the hub icon");
        int box = SizeToken.HUB_TILE_ICON_BOX.value();
        int size = SizeToken.HUB_TILE_ICON.value();
        float x = card.bounds().x() + Space.SM.value() + Space.XXS.value();
        float y = card.bounds().y() + Space.SM.value();
        float inset = (box - size) * .5f;
        int[] paints = new int[2];
        var output = (IRenderContext) Proxy.newProxyInstance(IRenderContext.class.getClassLoader(),
                new Class<?>[]{IRenderContext.class}, (p, method, args) -> {
                    if (method.getName().equals("submitSvg") && args[0] == svg) {
                        var r = (Rect2f) args[1];
                        if (r.x() == x+inset && r.y() == y+inset && r.width() == size && r.height() == size)
                            paints[0]++;
                    }
                    if (method.getName().equals("submitPixelRect") || method.getName().equals("submitSdfRect")) {
                        var r = (Rect2f) args[0];
                        if (r.x() == x && r.y() == y && r.width() == box && r.height() == box) paints[1]++;
                    }
                    return null;
                });
        card.renderBackground(output);
        if (paints[0] != 1 || paints[1] != 1 || card.isQuarantined())
            throw new AssertionError("logo draws="+paints[0]+" badge draws="+paints[1]);
        System.out.println("[LAB] hub logo " + size + "/" + box + " white=" + white + " transparent=" + transparent);
    }

    private static void nextTheme(Minecraft mc) throws Exception {
        for (var button : widgets(mc.gui.screen(),OreIconButton.class)) {
            if (OreToolCard.SVG_THEME.equals(field(button,"iconKey"))) {
                click(button,.5f);
                return;
            }
        }
        throw new AssertionError("missing theme button");
    }

    private static void favorite(Minecraft mc, boolean expected) throws Exception {
        var card = jaggerCard(mc);
        var star = (OreIconButton)field(card, "star");
        var b = star.bounds();
        if (card.hitTest(b.x() + b.width()/2, b.y() + b.height()/2) != star)
            throw new AssertionError("favorite action obscured");
        click(star, .5f);
        if (HiOreModCatalog.isFavorite(ID) != expected)
            throw new AssertionError("favorite toggle failed");
        System.out.println("[LAB] hub favorite=" + expected);
    }

    private static void search(Minecraft mc, String query, boolean match) throws Exception {
        var screen = mc.gui.screen();
        var input = widgets(screen, OreTextField.class).getFirst();
        // HiOre transfers typed characters to Minecraft's native EditBox while focused.
        input.setFocused(true);
        var nativeBox = screen.getFocused();
        if (nativeBox == null) throw new AssertionError("hub search has no input focus");
        for (int n = input.text().length(); n > 0; n--)
            nativeBox.keyPressed(new KeyEvent(InputConstants.KEY_BACKSPACE, 0, 0));
        query.codePoints().forEach(cp -> nativeBox.charTyped(new CharacterEvent(cp)));
        input.update(0);
        input.setFocused(false);
        if (!query.equals(input.text())) throw new AssertionError("query mismatch " + input.text());
        var cards = widgets(screen, OreToolCard.class);
        if (match && (cards.size() != 1 || !ID.equals(cards.getFirst().toolId())
                || !cards.getFirst().isEnabled() || !HiOreHub.HUB_LOGO.equals(field(cards.getFirst(), "glyph"))))
            throw new AssertionError("search results " + query + " " + cards);
        if (!match && !query.isEmpty() && !cards.isEmpty()) throw new AssertionError("stale search result");
        System.out.println("[LAB] search '" + query + "' cards=" + cards.size());
    }

    static boolean beforeWorld(Minecraft mc) throws Exception {
        if (titleDone) return false;
        if (title == null) {
            if (!(mc.gui.screen() instanceof TitleScreen start) || mc.gui.overlay() != null) return true;
            title = start;
            font = OreFonts.snapshot();
            HiOreModHubScreen.open(title);
        }
        switch (++ticks) {
            case 24, 42, 60 -> checkLayer(mc);
            case 29, 47, 65 -> nextTheme(mc);
            case 74 -> search(mc, "JAGGER", true);
            case 78 -> search(mc, "no_such_mod", false);
            case 82 -> search(mc, ID, true);
            case 86 -> search(mc, "惯性滑行", true);
            case 91 -> shot(mc, "title-search");
            case 94 -> search(mc, "", false);
            case 101 -> favorite(mc, true);
            case 108 -> favorite(mc, false);
            case 115 -> card(mc);
            case 141 -> shot(mc, "title-flight");
            case 147 -> mc.gui.screen().keyPressed(new KeyEvent(256,0,0));
            case 154 -> {
                if (mc.gui.screen() != title || !font.equals(OreFonts.snapshot()))
                    throw new AssertionError("wrong title or font after Esc " + mc.gui.screen());
                System.out.println("[LAB] title hub returned to exact parent and restored font");
                titleDone = true;
            }
        }
        return true;
    }

    static boolean step(Minecraft mc, int t) throws Exception {
        Screen s = mc.gui.screen();
        switch (t) {
            case 0 -> KeyMapping.click(InputConstants.Type.KEYSYM.getOrCreate(InputConstants.KEY_H));
            case 16 -> shot(mc,"world-hub");
            case 20 -> card(mc);
            case 30 -> {
                click(widgets(s,OreToggle.class).getFirst(),.5f);
                click(widgets(s,OreSlider.class).get(4),.90f);
            }
            case 43 -> shot(mc,"flight-curve");
            case 47 -> nav(s,"input");
            case 59 -> shot(mc,"flight-input");
            case 63 -> nav(s,"camera");
            case 75 -> shot(mc,"flight-camera");
            case 79 -> nav(s,"road");
            case 92 -> shot(mc,"ground");
            case 96 -> nav(s,"aids");
            case 110 -> shot(mc,"ground-aids");
            case 114 -> nav(s,"camera");
            case 128 -> shot(mc,"ground-view");
            case 132 -> nav(s,"input");
            case 145 -> shot(mc,"ground-input");
            case 149 -> nav(s,"ship");
            case 162 -> shot(mc,"ship");
            case 166 -> nav(s,"input");
            case 179 -> shot(mc,"ship-input");
            case 183 -> nav(s,"camera");
            case 195 -> shot(mc,"ship-camera");
            case 199 -> nav(s,"heli");
            case 212 -> shot(mc,"heli");
            case 216 -> nav(s,"input");
            case 229 -> shot(mc,"heli-input");
            case 233 -> nav(s,"camera");
            case 245 -> shot(mc,"heli-camera");
            case 249 -> nav(s,"switch");
            case 263 -> {
                var drawer = host(s).scene().tree().overlayManager().top();
                if (!(drawer instanceof OreModSwitcherDrawer d) || !d.isOpen() || s.shouldCloseOnEsc())
                    throw new AssertionError("switcher not active");
                shot(mc,"switcher");
            }
            case 267 -> host(s).openModSwitcher(ID+":settings");
            case 273 -> nav(s,"hub");
            case 282 -> card(mc);
            case 292 -> nav(s,"close");
            case 302 -> {
                if (s!=null || !font.equals(OreFonts.snapshot())) throw new AssertionError("bad return "+s);
                System.out.println("[LAB] in-game H opened hub, toured four pages, restored font and game");
                return true;
            }
        }
        return false;
    }
}

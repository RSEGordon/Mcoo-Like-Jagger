package lab;

import dev.hiore.adapter262.HiOreHost;
import dev.hiore.adapter262.HiOreScreenRegistry;
import dev.hiore.components.*;
import dev.mcoo.aerobatics.config.WorkshopDraft;
import dev.mcoo.aerobatics.config.WorkshopDraft.Axis;
import net.minecraft.client.Minecraft;

final class GarageCheck {
    private static WorkshopDraft advanced(Object screen) throws Exception {
        return (WorkshopDraft)field(field(screen,"garage"),"workshop");
    }
    private static void tab(Object screen, int index) throws Exception {
        var host = (HiOreHost)field(screen,"host");
        click(host.scene().root().children().stream().filter(OreTabs.class::isInstance).findFirst().orElseThrow(),
                (index+.5f)/4);
    }
    private static void workshopButton(Object screen, int index) throws Exception {
        var host = (HiOreHost)field(screen,"host");
        click(host.scene().root().children().stream().filter(OreButton.class::isInstance).toList().get(index),.5f);
    }
    private static float[] expected;
    private static double expectedSplit;
    static boolean workshop(Minecraft mc, int t, boolean awd) throws Exception {
        var cfg = dev.mcoo.aerobatics.AerobaticsClient.settings();
        String car = "ford_mustang_65:mustang_65";
        if (t == 0) {
            cfg.groundEnabled = cfg.linkedEditor = true;
            mc.player.connection.sendCommand("flymetothemcoo give @s " + car);
        }
        if (t == 22) HiOreScreenRegistry.open("flymetothemcoo:garage");
        var screen = mc.gui.screen();
        if (t == 45 || t == 140 || t == 200 || t == 255)
            screen.getClass().getMethod("showDefinition",String.class,String.class).invoke(screen, car, "");
        if (t == 60 || t == 150 || t == 210 || t == 265)
            screen.getClass().getMethod("openTuningFromWarehouse").invoke(screen);
        if (t == 68 || t == 158 || t == 218) {
            var draft = (dev.mcoo.aerobatics.config.Settings)field(screen, "settings");
            var host = (HiOreHost)field(screen,"host");
            var sliders = host.scene().root().children().stream().filter(OreSlider.class::isInstance).toList();
            if (sliders.size() != (awd ? 8 : 7)) throw new AssertionError("wrong drivetrain");
            if (t == 68) {
                if (awd) {
                    click(sliders.getFirst(), .75f);
                    expectedSplit = draft.frontBias;
                    if (expectedSplit <= 0) throw new AssertionError("AWD split unchanged");
                }
                click(sliders.get(awd ? 4 : 3), .7f);
                saved = draft.groundDrift;
                if (saved == 0) throw new AssertionError("unchanged draft");
            } else {
                System.out.println("[LAB] workshop readback=" + draft.groundDrift);
                if (Math.abs(draft.groundDrift-saved)>.001) throw new AssertionError("server readback");
                var advanced = advanced(screen);
                if (Math.abs(draft.frontBias-expectedSplit) > .001) throw new AssertionError("AWD split");
                var actual = advanced.snapshot();
                for (int i=0; i<expected.length; i++) {
                    if (Math.abs(actual[i]-expected[i]) > .001) throw new AssertionError("advanced axis " + i);
                }
                System.out.println("[LAB] advanced readback=" + java.util.Arrays.toString(advanced.snapshot()));
                if (Math.abs(advanced.get(Axis.TIRE_REAR)-.24f)>.001 || Math.abs(advanced.get(Axis.HEIGHT)-.55f)>.001
                        || Math.abs(advanced.get(Axis.AERO_FRONT)-.42f)>.001 || advanced.changed())
                    throw new AssertionError("advanced server readback");
                if (t == 158) return false;
                cfg.linkedEditor = false;
                screen.onClose();
            }
        }
        if (t == 72 || t == 82 || t == 94 || t == 106 || t == 275) Probe.shot(mc);
        if (t == 74 || t == 161) tab(screen,1);
        if (t == 78) workshopButton(screen,2);
        if (t == 81) {
            var host = (HiOreHost)field(screen,"host");
            var slider = host.scene().root().children().stream().filter(OreSlider.class::isInstance).findFirst().orElseThrow();
            click(slider,.62f);
            if (advanced(screen).get(Axis.TIRE_FRONT) <= 0) throw new AssertionError("front pressure edit");
        }
        if (t == 84) tab(screen,2);
        if (t == 88) workshopButton(screen,4);
        if (t == 96) tab(screen,3);
        if (t == 100) workshopButton(screen,3);
        if (t == 108) {
            if (advanced(screen).changes() != 21) throw new AssertionError("expected all advanced axes");
            expected = advanced(screen).snapshot();
            var host = (HiOreHost)field(screen,"host");
            click(host.scene().root().children().stream().filter(OreButton.class::isInstance).toList().getLast(),.5f);
        }
        if (t == 165 || t == 173) workshopButton(screen,1);
        if (t == 169) {
            if (!advanced(screen).changed()) throw new AssertionError("stock preview");
            workshopButton(screen,0);
        }
        if (t == 172 && advanced(screen).changed()) throw new AssertionError("undo failed");
        if (t == 177) screen.onClose();
        if (t == 280 && field(screen,"tuningModal")==null) throw new AssertionError("missing native modal");
        return t >= 285;
    }

    static final String jeep="jurassic_park_jeep:jurassic_park_jeep";
    static String id;
    static double saved;
    static boolean official(Minecraft mc,int t) throws Exception {
        var cfg=dev.mcoo.aerobatics.AerobaticsClient.settings();
        if(t==0) {
            if(!dev.mcoo.aerobatics.AerobaticsClient.serverEditor()) throw new AssertionError("no official API");
            cfg.groundEnabled=cfg.linkedEditor=true;
            cfg.groundGear=-.6;
            mc.player.connection.sendCommand("flymetothemcoo give @s "+jeep);
        }
        if(t==22) HiOreScreenRegistry.open("flymetothemcoo:garage");
        var screen=mc.gui.screen();
        if(t==45) screen.getClass().getMethod("showDefinition",String.class,String.class).invoke(screen,jeep,"");
        if(t==52 || t==110 || t==171) screen.getClass().getMethod("openMaintenance").invoke(screen);
        if(t==60 || t==118 || t==179) click((OreButton)field(field(screen,"maintenanceModal"),"tuningButton"),.5f);
        if(t==68 || t==126) {
            var draft=(dev.mcoo.aerobatics.config.Settings)field(screen,"settings");
            var host=(HiOreHost)field(screen,"host");
            var sliders=host.scene().root().children().stream().filter(OreSlider.class::isInstance).toList();
            if(sliders.size()!=8) throw new AssertionError("expected AWD");
            if(t==68) {
                if(draft.groundGear!=0) throw new AssertionError("local override leaked");
                click(sliders.get(0),.75f); click(sliders.get(4),.72f);
                saved=draft.groundDrift;
                if(saved==0 || draft.frontBias<=0) throw new AssertionError("unchanged draft");
            } else {
                System.out.println("[LAB] server readback drift="+draft.groundDrift+" front="+draft.frontBias);
                if(Math.abs(draft.groundDrift-saved)>.001 || draft.frontBias<=0 || cfg.groundGear!=-.6) throw new AssertionError("server state");
                cfg.linkedEditor=false;
                screen.onClose();
            }
        }
        if(t==72 || t==188) Probe.shot(mc);
        if(t==78) {
            var host=(HiOreHost)field(screen,"host");
            click(host.scene().root().children().stream().filter(OreButton.class::isInstance).toList().getLast(),.5f);
        }
        if(t==190 && field(screen,"tuningModal")==null) throw new AssertionError("missing native modal");
        return t>=195;
    }
    static Object field(Object obj,String key) throws Exception {
        var f=obj.getClass().getDeclaredField(key);
        f.setAccessible(true);
        return f.get(obj);
    }
    static void click(OreWidget button,float fraction) {
        var b=button.bounds();
        float x=b.x()+b.width()*fraction,y=b.y()+b.height()*.5f;
        if(!button.pointerDown(x,y)) throw new AssertionError("disabled "+button+" "+b);
        button.pointerUp(x,y);
    }
    static boolean run(Minecraft mc,int t,boolean plain) throws Exception {
        if (!plain && t==0) dev.mcoo.aerobatics.AerobaticsClient.settings().groundEnabled=false;
        if(t==0) mc.player.connection.sendCommand("flymetothemcoo give @s "+jeep);
        if(t==22) HiOreScreenRegistry.open("flymetothemcoo:garage");
        var screen=mc.gui.screen();
        if(t==48) screen.getClass().getMethod("showDefinition",String.class,String.class).invoke(screen,jeep,"");
        if(t==56 || t==104 || t==149) {
            var car=screen.getClass().getMethod("selectedInstance").invoke(screen);
            var uuid=(String)car.getClass().getMethod("instanceId").invoke(car);
            if(id!=null && !id.equals(uuid)) throw new AssertionError("selection lost");
            id=uuid;
            if(mc.player.isPassenger()) throw new AssertionError("expected stored car");
            var button=(OreButton)field(field(screen,"warehouseTab"),"tuningButton");
            if((button==null)!=plain) throw new AssertionError("wrong garage integration");
            System.out.println("[LAB] stored garage "+uuid+" plain="+plain);
            if(t==56) Probe.shot(mc);
            if(t==149) return true;
        }
        if(plain) return t>=61;
        if(t==56 || t==100) {
            var tab=field(screen,"warehouseTab");
            var button=(OreButton)field(tab,"tuningButton");
            var host=(HiOreHost)field(screen,"host");
            var b=button.bounds();
            float x=b.x()+b.width()/2,y=b.y()+b.height()/2;
            if(button.isEnabled() || button.pointerDown(x,y)) throw new AssertionError("disabled tuning accepted input");
            host.scene().tree().dispatch(new dev.hiore.components.platform.InputEvent(
                    dev.hiore.components.platform.IInputEvent.Kind.POINTER_MOVE,x,y,0,0,0));
            if(!(boolean)field(tab,"tuningHovered")) throw new AssertionError("no tuning hover");
            System.out.println("[LAB] disabled and hovered "+dev.flymetothemcoo.api.GarageTuning.disabledReasonKey());
        }
        if(t==57) Probe.shot(mc);
        if(t==58 || t==104) dev.mcoo.aerobatics.AerobaticsClient.settings().groundEnabled=true;
        if(t==94) dev.mcoo.aerobatics.AerobaticsClient.settings().groundEnabled=false;
        if(t==60 || t==108) {
            var button=(OreButton)field(field(screen,"warehouseTab"),"tuningButton");
            var b=button.bounds();
            if(((HiOreHost)field(screen,"host")).scene().root().hitTest(b.x()+20,b.y()+10)!=button)
                throw new AssertionError("enabled tuning obscured");
            click(button,.5f);
        }
        if(t==68 || t==116) {
            var host=(HiOreHost)field(screen,"host");
            var sliders=host.scene().root().children().stream().filter(OreSlider.class::isInstance).map(OreSlider.class::cast).toList();
            if(sliders.size()!=8) throw new AssertionError("sliders "+sliders.size());
            click(sliders.get(0),.85f);
            click(sliders.get(4),t==68?.75f:.1f);
            if(t==68) saved=((dev.mcoo.aerobatics.config.Settings)field(screen,"settings")).groundDrift;
        }
        if(t==72) Probe.shot(mc);
        if(t==77) {
            var host=(HiOreHost)field(screen,"host");
            click((OreWidget)host.scene().root().children().stream().filter(OreButton.class::isInstance).toList().getLast(),.5f);
        }
        if(t==120) screen.onClose();
        if(t==102 || t==146) {
            var draft=dev.mcoo.aerobatics.config.Settings.load(java.nio.file.Path.of("config/mcoo_like_jagger.json")).draft(id);
            if(saved==0 || draft.groundDrift!=saved || draft.frontBias<=0) throw new AssertionError("saved draft "+draft.groundDrift);
            System.out.println("[LAB] saved after "+t+" drift="+saved+" bias="+draft.frontBias);
        }
        return false;
    }
}

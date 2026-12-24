package dev.mcoo.aerobatics.integration;

import dev.isxander.controlify.api.ControlifyApi;
import dev.isxander.controlify.api.ControlifyEntrypoint;
import dev.isxander.controlify.api.action.ActionAccessor;
import dev.isxander.controlify.api.action.ActionEvents;
import dev.isxander.controlify.api.action.ActionLayerMode;
import dev.isxander.controlify.api.action.ActionSpec;
import dev.isxander.controlify.api.action.BuiltinActionLayers;
import dev.isxander.controlify.api.controller.Controller;
import dev.isxander.controlify.api.ingame.look.LookEvents;
import dev.isxander.controlify.api.screenop.ScreenBehaviour;
import dev.isxander.controlify.api.screenop.ScreenopEvents;
import dev.isxander.controlify.api.screenop.VirtualMouseMode;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import static dev.mcoo.aerobatics.integration.ControlifyCompat.Action.*;

/** Loaded by Controlify only. No optional class appears in the core entrypoint's type graph. */
public final class ControlifyCompat implements ControlifyEntrypoint {
    private static final Identifier FLIGHT = id("flight");
    private static final Identifier HELI = id("heli");
    private static final Identifier ROAD = id("road");
    private static final Identifier HEADING = id("heading");
    private static final Identifier SHIP_TRAVEL = id("ship_travel");
    private static final Identifier SHIP_NORMAL = id("ship_normal");
    private static final Identifier SHIP_ACRO = id("ship_acro");
    private static final Identifier SHIP_LOOK = id("ship_look");
    // Enum names are persisted as lower-case Controlify action IDs.
    enum Action {
        DOWN(FLIGHT),
        UP(FLIGHT),
        LEFT(FLIGHT),
        RIGHT(FLIGHT),
        INCREASE(FLIGHT),
        DECREASE(FLIGHT),
        YAW_LEFT(HEADING),
        YAW_RIGHT(HEADING),
        STRAFE_LEFT(FLIGHT),
        STRAFE_RIGHT(FLIGHT),
        SHIP_CLIMB(SHIP_NORMAL),
        SHIP_DESCEND(SHIP_NORMAL),
        SHIP_FORWARD(SHIP_NORMAL),
        SHIP_BACKWARD(SHIP_NORMAL),
        SHIP_STEER_LEFT(SHIP_NORMAL),
        SHIP_STEER_RIGHT(SHIP_NORMAL),
        SHIP_STRAFE_LEFT(SHIP_ACRO),
        SHIP_STRAFE_RIGHT(SHIP_ACRO),
        SHIP_ROLL_LEFT(SHIP_ACRO),
        SHIP_ROLL_RIGHT(SHIP_ACRO),
        SHIP_YAW_LEFT(SHIP_ACRO),
        SHIP_YAW_RIGHT(SHIP_ACRO),
        SHIP_PITCH_DOWN(SHIP_ACRO),
        SHIP_PITCH_UP(SHIP_ACRO),
        ROAD_DRIVE(ROAD),
        ROAD_REVERSE(ROAD),
        ROAD_STEER_LEFT(ROAD),
        ROAD_STEER_RIGHT(ROAD),
        ROAD_HANDBRAKE(ROAD),
        ROAD_FOOTBRAKE(ROAD),
        ROAD_LOOK_LEFT(ROAD),
        ROAD_LOOK_RIGHT(ROAD),
        ROAD_LOOK_UP(ROAD),
        ROAD_LOOK_DOWN(ROAD),
        ROAD_REAR(ROAD),
        STAR_THRUST(SHIP_ACRO),
        STAR_BRAKE(SHIP_ACRO),
        STAR_RISE(SHIP_ACRO),
        STAR_SINK(SHIP_ACRO),
        STAR_BOOST(SHIP_ACRO),
        STAR_VIEW_LEFT(SHIP_LOOK),
        STAR_VIEW_RIGHT(SHIP_LOOK),
        STAR_VIEW_UP(SHIP_LOOK),
        STAR_VIEW_DOWN(SHIP_LOOK),
        STAR_SLIDE_MODE(SHIP_LOOK),
        HELI_RAISE(HELI),
        HELI_LOWER(HELI),
        HELI_LEFT(HELI),
        HELI_RIGHT(HELI),
        HELI_HOVER(HELI),
        HELI_FINE(HELI),
        HELI_LEVEL(HELI),
        HELI_FORWARD(HELI),
        HELI_BACK(HELI),
        HELI_BANK_L(HELI),
        HELI_BANK_R(HELI),
        HELI_VIEW_L(HELI),
        HELI_VIEW_R(HELI),
        HELI_VIEW_U(HELI),
        HELI_VIEW_D(HELI),
        ROAD_SHIFT_UP(ROAD),
        ROAD_SHIFT_DOWN(ROAD),
        PLANE_LOOK(FLIGHT),
        PLANE_REAR(FLIGHT),
        PLANE_VIEW_UP(HEADING),
        PLANE_VIEW_DOWN(HEADING),
        STAR_LOOK(SHIP_ACRO),
        STAR_REAR(SHIP_ACRO);

        final Identifier layer;
        final String path;

        Action(Identifier layer) {
            this.layer = layer;
            path = name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private final java.util.EnumMap<Action, ActionAccessor> actions = new java.util.EnumMap<>(Action.class);

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, path);
    }

    @Override public void onControlifyInitialize() {
        ActionEvents.REGISTER_LAYERS.subscribeForever(registry -> {
            registry.layer(ROAD).mode(ActionLayerMode.OVERLAY).requires(BuiltinActionLayers.IN_GAME)
                    .above(BuiltinActionLayers.IN_GAME).below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> AerobaticsClient.driving()).register();
            registry.layer(FLIGHT).mode(ActionLayerMode.OVERLAY).requires(BuiltinActionLayers.IN_GAME)
                    .above(BuiltinActionLayers.IN_GAME).below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> AerobaticsClient.flying() && !AerobaticsClient.spaceshipPiloting() && !AerobaticsClient.helicopter()).register();
            registry.layer(HELI).mode(ActionLayerMode.OVERLAY).requires(BuiltinActionLayers.IN_GAME)
                    .above(BuiltinActionLayers.IN_GAME).below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> AerobaticsClient.flying() && AerobaticsClient.helicopter()).register();
            // Free Look returns just the right stick to Controlify. Throttles stay bound.
            registry.layer(HEADING).mode(ActionLayerMode.OVERLAY).requires(FLIGHT).above(FLIGHT)
                    .below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> !FlightProvider.freeLook()).register();
            registry.layer(SHIP_TRAVEL).mode(ActionLayerMode.OVERLAY).requires(BuiltinActionLayers.IN_GAME)
                    .above(BuiltinActionLayers.IN_GAME).below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> AerobaticsClient.spaceshipPiloting()).register();
            registry.layer(SHIP_NORMAL).mode(ActionLayerMode.OVERLAY).requires(SHIP_TRAVEL).above(SHIP_TRAVEL)
                    .below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> !AerobaticsClient.flying()).register();
            registry.layer(SHIP_ACRO).mode(ActionLayerMode.OVERLAY).requires(SHIP_TRAVEL).above(SHIP_TRAVEL)
                    .below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> AerobaticsClient.flying()).register();
            registry.layer(SHIP_LOOK).mode(ActionLayerMode.OVERLAY).requires(SHIP_ACRO).above(SHIP_ACRO)
                    .below(BuiltinActionLayers.RADIAL_MENU)
                    .activeWhen(mc -> !FlightProvider.freeLook()).register();
        });
        ActionEvents.REGISTER_ACTIONS.subscribeForever(registry -> {
            for (var action : Action.values()) {
                actions.put(action, registry.register(ActionSpec.builder().id(id(action.path))
                        .category(Component.translatable("key.category.mcoo_like_jagger.controls"))
                        .name(Component.translatable("key.mcoo_like_jagger." + action.path))
                        .layer(action.layer).build()));
            }
            PadInput.attach(() -> read(ControlifyApi.get()));
            FlightProvider.padViewSource = () -> padView;
            SpaceshipControls.viewSource = () -> view;
            HelicopterControls.heliSource = () -> readHeli(ControlifyApi.get());
            if (AerobaticsClient.groundAvailable()) GroundProvider.attach(() -> readRoad(ControlifyApi.get()));
        });
        ActionEvents.REGISTER_PROXIES.subscribeForever(manager -> {
            var controls = AerobaticsClient.controls();
            for (var key : controls.ship.all) manager.dontAutoProxyKeyMapping(key);
            for (var key : controls.heli.all) manager.dontAutoProxyKeyMapping(key);
            for (var key : controls.ground.all) manager.dontAutoProxyKeyMapping(key);
            for (var key : controls.flight.axes) manager.dontAutoProxyKeyMapping(key);
            manager.dontAutoProxyKeyMapping(controls.flight.strafeLeft);
            manager.dontAutoProxyKeyMapping(controls.flight.strafeRight);
            // Toggle and settings remain standard mod key proxies in Controlify.
        });
        LookEvents.REGISTER.subscribeForever(registry -> {
            for (Identifier layer : new Identifier[] {FLIGHT, SHIP_LOOK, HELI}) {
                registry.registerScaler(layer, controller -> (context, scales) -> {
                    if (AerobaticsClient.flying() && !FlightProvider.freeLook()) {
                        scales.rate(0, 0);
                        scales.direct(0, 0);
                    }
                });
            }
        });
        ScreenopEvents.REGISTER_SCREEN_BEHAVIOURS.subscribeForever(registry ->
                registry.register(AerobaticsScreen.class, context -> {
                    context.virtualMouse().setMode(VirtualMouseMode.ENABLED);
                    return new ScreenBehaviour() {};
                }));
    }

    private float axis(Controller controller, Action binding) {
        var action = actions.get(binding).onOrNull(controller);
        if (action == null) return 0;
        float value = action.continuous().getContinuous();
        return value == 0f && action.latch().isLatchActive() ? 1f : value;
    }

    private HelicopterControls.HeliPad readHeli(ControlifyApi api) {
        if (!api.currentInputMode().isController()) return null;
        var c=api.getCurrentController().orElse(null);
        if (c==null) return null;
        return new HelicopterControls.HeliPad(axis(c, HELI_RAISE)-axis(c, HELI_LOWER),axis(c, HELI_RIGHT)-axis(c, HELI_LEFT),axis(c, HELI_FORWARD)-axis(c, HELI_BACK),
                axis(c, HELI_BANK_R)-axis(c, HELI_BANK_L),axis(c, HELI_VIEW_R)-axis(c, HELI_VIEW_L),axis(c, HELI_VIEW_D)-axis(c, HELI_VIEW_U),
                axis(c, HELI_HOVER)>.5f,axis(c, HELI_FINE)>.5f,axis(c, HELI_LEVEL)>.5f);
    }

    private GroundProvider.Pedals readRoad(ControlifyApi api) {
        var c = api.getCurrentController().orElse(null);
        if (c == null || !api.currentInputMode().isController()) return null;
        return new GroundProvider.Pedals(axis(c, ROAD_DRIVE), axis(c, ROAD_REVERSE), axis(c, ROAD_STEER_LEFT), axis(c, ROAD_STEER_RIGHT), axis(c, ROAD_HANDBRAKE) > .5f,
                axis(c, ROAD_LOOK_RIGHT) - axis(c, ROAD_LOOK_LEFT), axis(c, ROAD_LOOK_DOWN) - axis(c, ROAD_LOOK_UP), axis(c, ROAD_REAR) > .5f,
                axis(c, ROAD_SHIFT_UP) > .5f, axis(c, ROAD_SHIFT_DOWN) > .5f, axis(c, ROAD_FOOTBRAKE) > .5f);
    }

    private SpaceshipControls.ShipView view = SpaceshipControls.ShipView.IDLE;
    private FlightProvider.PadView padView;
    private boolean awaitCenter;
    private boolean wasShip;

    // Share the horizontal stick with yaw/roll. Releasing a shoulder while the
    // stick is deflected must not turn the vehicle until the stick centers.
    private boolean viewStick(Controller c, boolean ship, float x, float y, boolean fine) {
        boolean rear = axis(c, ship ? STAR_REAR : PLANE_REAR) > .5f;
        boolean look = axis(c, ship ? STAR_LOOK : PLANE_LOOK) > .5f;
        double radius = Math.hypot(x, y);
        if (rear || look) {
            float gain = radius > .1 ? (float)((Math.min(1, radius) - .1) / (.9 * radius)) : 0;
            padView = new FlightProvider.PadView(rear, x * gain * 150, y * gain * 65);
        }
        awaitCenter = rear || look || fine || (ship == wasShip && awaitCenter && radius > .08);
        wasShip = ship;
        return awaitCenter;
    }

    private PadInput read(ControlifyApi api) {
        padView = null;
        view = SpaceshipControls.ShipView.IDLE;
        if (!api.currentInputMode().isController()) return null;
        Controller c = api.getCurrentController().orElse(null);
        if (c == null) return null;
        if (AerobaticsClient.spaceshipPiloting()) {
            float climb = axis(c, SHIP_CLIMB), descend = axis(c, SHIP_DESCEND);
            float forward = axis(c, SHIP_FORWARD), backward = axis(c, SHIP_BACKWARD);
            if (!AerobaticsClient.flying()) {
                return new PadInput(0, 0, 0, 0, climb, descend,
                        axis(c, SHIP_STEER_LEFT), axis(c, SHIP_STEER_RIGHT), 0, 0, forward, backward);
            }
            float x = axis(c, STAR_VIEW_RIGHT)-axis(c, STAR_VIEW_LEFT), y = axis(c, STAR_VIEW_DOWN)-axis(c, STAR_VIEW_UP);
            boolean slide = axis(c, STAR_SLIDE_MODE) > .5f;
            boolean blocked = viewStick(c, true, x, y, slide);
            slide &= padView == null;
            double radius = Math.hypot(x,y);
            float scale = slide && radius > .08 ? (float)(.45*Math.pow((Math.min(1,radius)-.08)/.92,1.5)/radius) : 0;
            view = new SpaceshipControls.ShipView(axis(c, STAR_BOOST)>.5f,x*scale,-y*scale);
            float bank = axis(c, SHIP_ROLL_RIGHT) - axis(c, SHIP_ROLL_LEFT);
            if (blocked) bank = 0;
            else if (bank == 0 && Math.abs(x) > .08f) bank = Math.copySign((Math.abs(x) - .08f) / .92f, x);
            return new PadInput(axis(c, SHIP_PITCH_DOWN),axis(c, SHIP_PITCH_UP),Math.max(0,-bank),Math.max(0,bank),axis(c, STAR_RISE),axis(c, STAR_SINK),
                    axis(c, SHIP_YAW_LEFT),axis(c, SHIP_YAW_RIGHT),axis(c, SHIP_STRAFE_LEFT),axis(c, SHIP_STRAFE_RIGHT),axis(c, STAR_THRUST),axis(c, STAR_BRAKE));
        }
        float left = axis(c, YAW_LEFT), right = axis(c, YAW_RIGHT);
        if (viewStick(c, false, right-left, axis(c, PLANE_VIEW_DOWN)-axis(c, PLANE_VIEW_UP), false))
            left = right = 0;
        return new PadInput(axis(c, DOWN), axis(c, UP), axis(c, LEFT), axis(c, RIGHT),
                axis(c, INCREASE), axis(c, DECREASE), left, right, axis(c, STRAFE_LEFT), axis(c, STRAFE_RIGHT));
    }
}

# Mcoo Like Jagger reference

## Release scope

This document records the integration boundary and the road-grip control model for the `3.1.13+26.2` release.

## Runtime ownership

- **FlyMe** remains the server-authoritative vehicle and motion layer. Jagger does not replace FlyMe's rigid-body solver.
- **HiOre** supplies the client UI and the public vehicle telemetry exposed to the client.
- **Jagger** is a client-only control add-on. It shapes keyboard, controller, brake, steering, drift, ABS, TCS, camera and HUD inputs through the published API.
- The road-grip code is an input-side estimate. It is used to choose control paths and recovery timing. It does not write position, yaw, wheel forces or server state.

## Ground-control data flow

1. `GroundProvider.sample` reads FlyMe ground status, chassis velocity, wheel telemetry and the active vehicle parameters.
2. `WheelFeedback` reduces per-wheel samples into front and rear slip channels while preserving the server `SPIN` flag.
3. `RoadGripSimulation` estimates front and rear demand from chassis-forward speed, planar speed, drift angle, yaw rate, wheelbase and axle slip.
4. `GroundProvider` uses the estimate to keep powered slides in the dynamic path, release recovery to FlyMe after an authoritative spin, and allow a low-speed drift downshift without forcing the rear axle to recover with the front axle.
5. `RoadControl` applies the final smoothed input and the normal FlyMe sink receives throttle, steering, brake and handbrake values.

## Important behavior rules

- Chassis-forward speed and planar speed are separate signals. A sideways slide can have low forward projection while still moving quickly.
- Front and rear demand are tracked independently. Rear slip alone must not restore front grip or clear a real server spin.
- A powered slide keeps the drive request alive until the authoritative recovery path is active. This prevents a lost wheel frame from becoming an unintended lift-off.
- A dedicated foot brake stays on FlyMe's normal brake path. It does not inject reverse throttle.
- Handbrake input explicitly keeps rotation available. Automatic spin recovery is released only when the handbrake is up and the measured state has cleared for several ticks.

## Verification

From the repository root, use the prepared offline toolchain.

```powershell
./gradlew.bat check --offline --warning-mode fail
./gradlew.bat roadGripTest --offline
```

The isolated client scenarios are in `tools/probe/`. Ground scenarios include `spin_power`, `spin_lock`, `spin_brake`, `road_pad`, `wheel_assists` and `brake_turn_s_entry`. The probe client is separate from the user's normal instance and must remain isolated.

Manual validation sequence:

1. Load a single-player test world with a supported ground vehicle.
2. Hold `W` and steer until the rear axle is sliding.
3. Keep `W` held while the body loses attitude.
4. Observe that the vehicle keeps a controlled drive request, then recovers gradually after FlyMe reports the authoritative spin state has cleared.
5. Repeat with `S` and steering to confirm that braking does not cancel steering.

## Dependency baseline

- Minecraft Java `26.2`
- Java `25`
- Fabric Loader `0.19.3` or newer
- Fabric API `0.159.0` or newer
- HiOre `26.70.90+26.2` or newer
- FlyMe `26.80.155+26.2` recommended for the full wheel-feedback path

The installed client contains one Jagger jar only. Keep the matching FlyMe and HiOre versions together when comparing telemetry.

<img src="branding/mcoo-like-jagger-icon.svg" align="right" width="108" alt="Jagger">

# Mcoo Like Jagger

[简体中文](README.md) · **English**

**Aerobatics and advanced driving · Minecraft Java 26.2 · Fabric · 3.2.1**

Jagger is a client-side add-on for Fly Me to the Mcoo (FlyMe). Fly loops, hover a helicopter, or pilot a starship with a keyboard and mouse or a controller. On the ground, set up driver assists for each car and track your gears, RPM, and drift score on the race HUD.

[Download 3.2.1](https://github.com/RSEGordon/Mcoo-Like-Jagger/releases/tag/v3.2.1%2B26.2) · [Quick start](#quick-start) · [Advanced driving](#advanced-driving) · [Vehicle tuning](#vehicle-tuning) · [Aerobatics](#aerobatics) · [FAQ](#faq) · [Development and testing](#development-and-testing)

## Quick start

**Upgrading to 3.2.1?** Close Minecraft, check that HiOre is version 26.70.90 or later and replace the old Jagger file in the client’s `mods` folder with [mcoo-like-jagger-3.2.1+26.2.jar](https://github.com/RSEGordon/Mcoo-Like-Jagger/releases/download/v3.2.1%2B26.2/mcoo-like-jagger-3.2.1%2B26.2.jar). Settings, vehicle profiles and key bindings carry over. Skip the `-sources` archive.

**First time?** Use Minecraft Java 26.2 and install one copy of each mod in the appropriate `mods` folder.

| Where | What to install |
| --- | --- |
| Client runtime | Java 25, Fabric Loader ≥ 0.19.3, Fabric API ≥ 0.159.0 |
| Client mods | [FlyMe](https://github.com/McooServers/FlyMetotheMcoo/releases) ≥ 26.63.125+26.2, [HiOre 2.0](https://github.com/McooServers/HiOre/releases/tag/v26.70.98%2B26.2) ≥ 26.70.90+26.2, Jagger 3.2.1 |
| Multiplayer server | A compatible FlyMe build, its dependencies, and vehicle packs. **Install Jagger on the client only.** |
| Optional extras | For controllers, install [Controlify](https://github.com/isXander/Controlify) 4.1.0+mc26.2 and YACL. For flight instruments, install FlightAssistant Continued and its dependencies. |

> We recommend [FlyMe 26.80.155](https://github.com/McooServers/FlyMetotheMcoo/releases/tag/v26.80.155%2B26.2) on both client and server. Inertial coast needs support on both ends. Older connections retain cruise control. ABS and TCS require wheel feedback and a vehicle pack that declares its drivetrain.

Press **H** in a world to open the HiOre mod hub and choose **Mcoo Like Jagger** next to the white logo. You can also open the FlyMe hangar with **V** and use its mod switcher. Use your own keys if you changed the defaults.

**Jagger 3.2.1 opens settings in the HUD layout by default.** Choose a vehicle below the circular white logo and JAGGER wordmark at the top left. The top-right switch affects that vehicle type only. At the bottom left, the grid icon opens the **Mod hub** and **×** closes settings.

- **Pop out settings.** Click **↗** on the right panel to keep its controls available while you work on another tab. Click **↙** or double-click the title bar to dock it. Changing vehicle types docks all floating settings panels.
- **Check versions.** Click **About** next to the version under the logo to see the installed versions of Jagger and its dependencies. In the classic layout, use **About** in the sidebar.
- **Arrange windows.** Drag the title bar of the settings or preview window to move it. Click **−** to minimize the window, then click its sidebar icon to restore it. **Reset layout** docks all floating settings panels and restores the default layout.
- **Adjust response and framing.** Drag up or down on the stick or steering curve to change the output at half travel. Open **Camera & HUD** (**Camera** on the ground vehicle tab) to preview offsets and distance from behind the vehicle.
- **Change layouts.** Select **Classic** at the bottom to access **Switch mod**. Choose **Use HUD** in the classic sidebar to switch back.

Settings save automatically. Submit workshop edits separately.

| What you want to do | Where to start |
| --- | --- |
| Take your first drive | Ground → Quick setup → **Daily** turns on advanced driving |
| Keep FlyMe controls and add a speedometer | Ground → Camera & HUD → **Race HUD (both modes)** |
| Tune a car | Enable **Advanced driving** and **Use linked tuning editor**, then click the car's tuning icon in the hangar |
| Fly a fixed-wing aircraft | Enable **Aerobatics**. Leave **Simple flight assist** on for your first flight |
| Fly a helicopter | Enable aerobatics separately on the **Helicopter** tab |
| Pilot the Droplet | Adjust controls on the **Starship** tab. You can summon the Droplet only in the End |

## Advanced driving

Choose a preset under **Ground → Quick setup**. Each preset enables advanced driving and selects automatic transmission. You can then adjust individual assists or switch to manual.

| Preset | ABS | Traction control (TCS) | Stability control (ESC) | Countersteer assist |
| --- | --- | --- | --- | --- |
| Daily | On | On | On | On |
| Race | On | Off | Off | Off |
| Drift | Off | Off | Off | Off |

Set defaults for new cars while on foot. While driving, changes to assists and camera settings apply to that car. **The Advanced driving switch applies to all cars.** Turning it off restores FlyMe controls. The server keeps your saved tunes active.

### Driving controls

| Action | Keyboard | Controlify |
| --- | --- | --- |
| Accelerate | W | RT |
| Brake, then reverse once stopped | S | LT |
| Brake without reversing | Left Shift | Unbound by default |
| Steer | A / D | Left stick |
| Handbrake | Space | A |
| Shift up / down in manual | `]` / `[` | B / X |
| Look around | Left Alt by default | Right stick. Release to resume follow camera |
| Look straight back | — | Hold RB. Release to restore the stick or follow view |

- **To stop and stay put**, hold Left Shift. Holding S engages reverse after you stop. To put the foot brake on Space, select **Swap foot and hand brake keys** under Ground.
- **To practice drifting**, apply throttle into a turn or briefly pull the handbrake. Release the handbrake and stay on the throttle. Tap the opposite direction to catch the slide or hold it to change direction.
- **For launch control** on supported cars, hold the foot brake at a standstill, apply throttle to build power, then release the brake. For a burnout, hold the handbrake and apply throttle.

### Race HUD

Toggle **Race HUD (both modes)** under **Ground → Camera & HUD**. Switching it off restores the FlyMe dashboard.

| Mode | Needle | Center display |
| --- | --- | --- |
| Standard | Horizontal speed as a share of the speed limit in the current direction | D, N, or R |
| Advanced | Simulated engine RPM | Simulated gear, plus drift scoring and assist indicators on the HUD |

**Reading the indicators.** White means ready, yellow means active, and a gray underline means ground contact data is temporarily unavailable. Disabled assists stay hidden. ABS and TCS flash yellow for at least 0.25 seconds so you can spot brief interventions.

- **ABS** reduces brake pressure when the tires start to skid under braking. The handbrake bypasses ABS.
- **TCS** cuts throttle when the driven wheels spin. **ESC** reduces throttle as the slide grows.
- **High RPM at low speed** can indicate wheelspin. Version 3.1.6 fixes an unwanted shift into first gear and a drop to 900 RPM when sliding backward at full throttle. The HUD estimates engine RPM from throttle, tire slip, and four ticks of shared wheel rotation data. Individual wheel RPM is unavailable.

<details>
<summary>Drift scoring, warnings, and combos</summary>

- **Scoring** requires a grounded car drifting forward at a horizontal speed of at least 25 km/h. The slip angle must be at least 8° and below 75°.
- **Multiplier** increases by 0.5× for every two seconds accumulated between 20° and 55°, up to 5×. Base points per second peak between 35° and 55°.
- **Banking points** takes three seconds after a drift ends. A spin breaks the current combo but keeps banked points. Scores are local and reset when you switch cars or leave.
- **Warnings** appear when moving forward on the ground at 8 m/s or faster with at least 55° of slip. The server determines spin status when available. Otherwise, after a warning, Jagger estimates a spin at 75° of slip or when forward velocity drops below −1 m/s.

</details>

<details>
<summary>Pedal response, shifting, and the chase camera</summary>

Manual gears simulate throttle cuts and per-gear speed limits without extra pack fields. Automatic downshifts maintain power. During a server-confirmed spin, automatic shifts skip the extra throttle cut. Jagger simulates engine revs separately when the handbrake locks the wheels.

At speed, the foot brake ramps from 25% to 100% over four ticks and releases immediately. ABS can reduce that pressure. At low speeds or on connections without proportional pedals, the brake acts as an on/off switch.

W, A/D, and S reach full input in five, four, and three ticks respectively. Release takes up to three ticks. Press W and S or RT and LT together to overlap throttle and braking. Drive cuts out at the estimated wheel-lock threshold for the surface. Older servers fall back to emergency braking.

The left stick has an 8% dead zone. The right stick has a 10% dead zone and controls the view up to 150° horizontally and 65° vertically. The camera interpolates between frames and resumes following when the stick returns to center.

The chase camera orbits the car's center and looks down 10° by default, plus the pack's camera angle. Ground camera offsets are saved independently. Resetting them affects only this page. Adjust drift follow and dynamic zoom under **Camera & HUD**.

</details>

## Vehicle tuning

1. In **Ground → Quick setup**, enable **Advanced driving** and **Use linked tuning editor**.
2. Click the car's tuning icon in the hangar inventory. To import or export a setup, **Shift-click** the icon to open FlyMe's native workshop.
3. Switch pages freely. Presets and **Undo page changes** affect only the current page. **Esc** or Cancel discards all unsaved edits.
4. **Store the car or park it on the ground** at 0.5 m/s or slower before applying. The server saves all pages together for that specific car. Reopen the editor to see the values after the server applies the pack's limits.

The linked editor offers up to 29 settings, depending on the vehicle pack and FlyMe version. Aircraft and older packs without a drivetrain declaration use FlyMe's native workshop.

| Page | Settings |
| --- | --- |
| Basic & LSD | Gearing, drift balance, brake bias, suspension, steering, acceleration and coast lock, AWD front torque split |
| Tires & alignment | Front and rear pressures, camber, and toe |
| Suspension | Front and rear anti-roll bars, springs, compression and rebound damping, ride height |
| Power & braking | Low-end torque, front and rear downforce, front brake bias, braking force, differential preload |

<details>
<summary>Older FlyMe versions, tune storage, and pack format</summary>

| FlyMe build | Behavior |
| --- | --- |
| Official 26.70.137 (API 1.9) | Open the linked editor from the inventory tuning icon. No per-wheel feedback, so ABS and TCS controls and indicators stay hidden |
| Official 26.67.133 (API 1.8) | Open the hangar's maintenance menu and select performance tuning. The native editor opens by default. The server saves a tune for each vehicle instance |
| Legacy PR 26.69.135 (API 1.11) | Local tuning appears above the summon button and is disabled when advanced driving is off. Uses the older pack format |

Official builds do not automatically upload local tunes from the legacy PR. Check the build's capabilities as version numbers overlap across branches. When advanced settings are unchanged, Jagger uses the three-argument submission API.

Official vehicle packs declare `drivetrain` inside `ground`. For front- or rear-wheel drive, replace `AWD` with `FWD` or `RWD` and omit `front_torque_ratio`.

```json
{
  "drivetrain": {
    "layout": "AWD",
    "front_torque_ratio": 0.45,
    "lsd_accel": 0.65,
    "lsd_coast": 0.28
  }
}
```

</details>

## Aerobatics

The new FlyMe flight model carries angular momentum after release. Simple flight assist reduces corrections earlier as you approach level flight. Use an aerobatic wing for sustained inverted flight. A cruiser can still stall at negative angles of attack.

**Fixed-wing assist in 3.1.9** With Simple flight assist on, releasing the controls levels the wings upright or inverted. On aircraft with full roll authority, roll at least 95° in either direction and release to settle upside down. Keep rolling until the bank angle is within 85° of upright and release to return upright. Between 85° and 95°, the assist keeps its previous target.

In either orientation, the assist leaves pitch alone within 15° of cruise trim and gently corrects steeper angles to the nearest edge of that range. At default trim, releasing at 10° nose-up leaves pitch alone, while releasing at 25° nose-up brings the nose back to about 15° up. The assist does not hold altitude.

> **Controller views in 3.1.8** In fixed-wing aerobatics, hold **LB** and move the right stick to look around, or hold **RB** to look back. Release both to resume tracking. Center the stick before resuming yaw. In a starship, move the right stick to look around and hold **R3** to look back. LB and RB control roll.

Once you take the pilot's seat, Jagger handles aircraft types for which you enabled aerobatics. You can leave FlyMe's per-vehicle simulated flight switch off. **Simple flight assist** helps you level out by default. Turn it off for manual control of all three axes. Releasing the controls then preserves your attitude, subject to wind and FlyMe's limits.

### Fixed-wing aircraft

| Action | Default keyboard and mouse | Controlify |
| --- | --- | --- |
| Pitch down / up | Move mouse up / down in flight, or W / S | Left stick up / down |
| Roll left / right | A / D | Left stick left / right |
| Adjust yaw target | Move mouse horizontally | Right stick left / right |
| Increase / decrease throttle | Space / Left Shift | RT / LT |
| Free look | FlyMe free look, Left Alt by default | Hold LB + right stick, or hold RB to look back (3.1.7+) |
| Dismount | FlyMe's R key. In flight, press twice within 20 ticks | Bind FlyMe's dismount action |

**Looking around while inverted?** Hold Left Alt and move the mouse. Looking up always turns your view toward the canopy. Cockpit and F5 views respect the invert mouse Y setting. While you look around, mouse movement leaves the aircraft's heading alone. Release to face the nose again.

When both client and server support body-axis controls, you can pitch and roll continuously in flight. Hold S to pull into a loop. Pitch or roll input suspends auto-leveling. Watch your altitude and speed. Older servers retain their axis limits.

### Helicopters

**3.1.10** Center the left stick or stop moving the mouse to ease back to level while coasting. Apply opposite cyclic to slow down. Steep banks give you a brief window to continue the maneuver. A fast roll may carry through inverted, while a slow release usually takes the shorter path back. When terrain data is available, low clearance and rapid descent bring recovery forward. Cyclic input always takes priority.

**Emergency recovery** Release the cyclic and collective controls, then tap X. The assist unloads an inverted rotor and adds collective as the rotor turns upright to arrest the descent. With the governor active, it switches to hover near level and brakes horizontal movement. Move the cyclic or collective during recovery to cancel. Once hovering, press Space or controller A to exit. Allow plenty of altitude for rolls and recovery.

Take off manually. Once upright and airborne, engage hover. After a small movement or altitude adjustment, release the controls to hold the new position. Touching down or disabling the rotor governor cancels hover.

| Action | Keyboard and mouse | Controlify |
| --- | --- | --- |
| Adjust collective | W / S | RT / LT |
| Yaw | A / D | LB / RB |
| Pitch and roll | Mouse | Left stick |
| Look around | Hold Left Alt | Right stick |
| Toggle hover / emergency recovery | Space / X | A / X |
| Fine control | Left Shift | L3 |

### Droplet starship

Install the Droplet pack (`aerobatics:droplet`) in `config/flymetothemcoo/packs` on the server. On **Starship**, toggle acrobatic controls at the top right. Under **Controls**, adjust tethered steering, automatic banking and roll recovery. Under **Camera & HUD**, toggle the reticle, camera motion and speed-based FOV. All are on by default. Disable tethered steering for direct mouse control.

| Action in aerobatics mode | Keyboard and mouse | Controlify |
| --- | --- | --- |
| Take off | Hold Space for half a second | Hold A for half a second |
| Thrust / slow to a hover, then reverse | W / S | RT / LT |
| Boost | Hold Left Shift | B |
| Inertial coast (3.1.11) | Hold C | Hold Y |
| Steer / roll | Mouse / A and D | Left stick / LB and RB |
| Look around | Left Alt + mouse | Move the right stick to look around, or hold R3 to look back (3.1.8+) |
| Move toward the ship's roof / floor | Space / Left Ctrl | A / X |
| Strafe | Z toggles WASD translation | D-pad left/right. Hold L3 for fine adjustments with the right stick |

**Inertial coast** requires [FlyMe support](https://github.com/McooServers/FlyMetotheMcoo/pull/15) on both client and server. Release thrust, lift and strafe, then hold C or Y to turn the nose while keeping your current trajectory. Release to ease back toward the previous cruise target. Thrust, braking, translation and boost take priority. Older FlyMe versions keep cruise active.

**If telemetry drops** during coast or within a second of release, Jagger hands back control and the camera. It can resume the previous forward cruise target if fresh data returns within both five ticks and 300 ms of losing control, with the same pilot still aboard the same ship. Holding coast preserves the current velocity. Braking, applying thrust, opening a menu, losing focus or timing out cancels recovery.

From 3.1.11, automatic banking increases with speed and inherits your previous roll recovery setting on upgrade. You can toggle the two assists separately. Camera motion and speed-based FOV (up to +6°) also have independent switches.

**Automatic landing** is available within 10 blocks of the ground by default. With the ship upright and tilted no more than 30°, hold Left Ctrl (X on a controller) for half a second, then release. The ship brakes, levels out, and descends. Press Space (A) to cancel. The system needs to detect ground below you. Set the activation height from 0 to 32 blocks, with 0 disabling automatic landing.

**Lost thrust after hitting a wall?** Release thrust and boost, then press again. You can also reverse away immediately.

<details>
<summary>Standard controls, cruise, repairs, and pack parameters</summary>

In standard mode, use Space / Shift for altitude, W / S for forward and reverse, A / D for yaw, and Z / C to strafe. On a controller, use the left stick for forward and reverse and yaw, and RT / LT for altitude.

In aerobatics mode, press Z to translate along the ship's axes. W/S move up and down, A/D move sideways. Press Z again to exit. The old keyboard B and separate strafe bindings were removed. Rebind custom controls under **Starship → Keys & controller**. Hold Alt to look around as the camera rolls with the ship.

Standard mode brakes when you release thrust. Climbing and descending add up to 6° of pitch, while turning and strafing together add up to 12° of bank. Forward thrust stays horizontal.

In aerobatics mode, releasing thrust maintains cruise. Opening a menu clears cruise. Auto-leveling corrects roll while preserving your aiming pitch. Hold boost for full speed and release to resume cruise. Always-on boost in the hangar takes priority. The Droplet cruises at 45 m/s, boosts to 55 m/s, and can reverse or strafe at up to 10 m/s.

Droplet pack 1.0.5 has 150 durability. Four iron ingots and one diamond restore 75 points. Fuel options include coal, charcoal, blaze rods, and blaze powder. One unit of fuel lasts 130 blocks in normal flight.

Full roll input ramps roll by 26% per tick. Reversing input reduces the current roll by 32% per tick until it reaches zero. Opposite roll starts on the next tick. Third person shows the engine trail and pale blue ring. The pilot sees neither hull nor exhaust in first person. The Droplet has no wingtip vortices. Winged starships can enable them in the pack for the Overworld.

Release before the takeoff ring fills to cancel. Skimming the ground in flight does not initiate landing. Automatic landing levels the ship to within 1°, holds a steady hover for 0.75 seconds, then eases into descent over 0.6 seconds. Descent peaks at 2.24 blocks per second and slows to 0.4 near the ground. The throttle readout shows forward or reverse thrust as a percentage and reads zero in a hover.

Boost pulls the third-person camera back another 3.5 blocks. Models can read `variable.is_taking_off`, `variable.is_landing`, `variable.takeoff_progress`, and `variable.landing_progress`. The `variable.flight_phase` values are 0 parked, 1 confirming takeoff, 2 auto ascent, 3 confirming landing, 4 leveling, 5 stable hover, 6 descent, and 7 cruise. Add-ons can call `FlyMeApi.currentShipProgram()` or `FlyMeApi.shipProgram(instanceId)`.

</details>

## FAQ

### How do I open settings or fix a key conflict?

Under Minecraft's **Options → Controls → Key Binds**, find **Mcoo Like Jagger** and assign **Open settings** and **Toggle aerobatics**. Both start unbound. In **Keys & controller**, Esc cancels rebinding, Delete clears a binding, and a red exclamation mark flags a conflict. Remap controller actions in Controlify.

### Why are ABS and TCS missing?

Check that both FlyMe installations support per-wheel telemetry and that the pack declares `ground.drivetrain`. Older builds without the API hide the controls and indicators. A gray underline means the assists are paused until valid ground contact data returns. ABS and TCS still work with `driftSpin` disabled on the server.

### Can updating Jagger change how a car spins out?

Jagger handles driver input, assists, and instruments. FlyMe on the server calculates tire grip, rotation, and traction during a spin. The vehicle pack specifies the drivetrain. Updating only the client JAR leaves multiplayer server physics unchanged.

[FlyMe PR #13](https://github.com/McooServers/FlyMetotheMcoo/pull/13) covers sustained throttle during spins, steering under braking, and restoring a tune when you summon a car again. If your settings look right but the car feels stock after switching vehicles, park and reapply the tune. Check whether the server includes the fix. See the [physics test notes](tools/probe/FLYME-LAB.md) for details.

### Why is FlyMe still handling my aircraft?

Check the aircraft type's switch, the pilot seat, and the live status in settings. Jagger yields input and camera control if independent axes are unavailable or another add-on already has control. FlyMe continues to handle quadcopters and airships. Opening a menu pauses flight input while the camera follows the aircraft. Switching away from the game window releases control.

<details>
<summary>Controller compatibility and FlightAssistant Continued</summary>

Controllers are optional. In testing, MixinExtras 0.5.4 bundled with Loader 0.19.3 and YACL 3.9.7 caused a class cast error when entering a world. MixinExtras 0.5.5 resolved it. Skip this step if you already have 0.5.5 or newer. Controllers and flight instruments were tested separately. See the [test notes](TESTING.md).

While Jagger controls the aircraft, FlightAssistant Continued 3.2.0 uses the rendered camera's attitude for its horizon and pitch ladder. The ladder appears in first person and third person from behind. The front-facing view follows FlightAssistant's mirrored-view rules.

</details>

<details>
<summary>Configuration, input response, and camera offsets</summary>

Jagger saves settings in `config/mcoo_like_jagger.json`. Minecraft and Controlify save their own bindings. When Jagger releases control, it restores FlyMe's camera and mouse flight preferences.

| Field | Default | Meaning |
| --- | --- | --- |
| enabled | false | Aerobatics mode |
| assist | true | Simple flight assist |
| sensitivity | 0.15 | Mouse yaw and pitch target change, 0.01–1.00 degrees per pixel |
| response | 0.16 | Mouse yaw and pitch response, 0.05–0.30 |
| damping | 0.45 | Mouse yaw and pitch damping, 0.10–0.85 |
| trim | 0 | Center of the fixed-wing pitch band, −15° to 15°. Positive pitches down |
| stickCurve | 0 | Controlify stick response, −1 to +1. Zero is linear. Positive softens small inputs |
| cameraRight | 0 | Third-person horizontal offset, −8 to +8 blocks. Positive moves right |
| cameraUp | 0 | Third-person vertical offset, −8 to +8 blocks. Positive moves up |
| cameraDistance | 0 | Third-person distance offset, −16 to +16 blocks. Positive moves farther away |

Both F5 views orbit the aircraft's center and share offsets that rotate with the camera. **Reset offsets** restores the defaults. Offsets require active aerobatics and attitude follow. Holding FlyMe's free look key temporarily releases them. FlyMe checks for obstacles along the resulting camera direction and moves closer near walls. First person uses the pack's cockpit position.

Throttle or collective, pitch, roll, and supported independent strafing ramp up over roughly 3–5 ticks on a keyboard and return to zero within three ticks. Reversals pass through zero. Keyboard input takes priority on the same axis, and opposing keys cancel. Sticks default to linear response. Positive curve values soften small inputs, negative values sharpen them, and triggers remain proportional.

First person aligns with the nose. Fixed-wing free look allows ±90° of pitch. Small horizontal mouse movements use 75%–100% of normal yaw sensitivity. Fixed-wing leveling ramps up to 65% of manual speed. Helicopter recovery varies with attitude, speed and ground clearance.

</details>

## Development and testing

[Development references (中文)](REFERENCE.md) · [Test notes](TESTING.md) · [FlyMe experiments](tools/probe/FLYME-LAB.md) · [License](LICENSE) · [Third-party notices](NOTICE)

<details>
<summary>Build from source and prepare dependencies</summary>

Use JDK 25, Gradle 9.9.3, and the named Minecraft 26.2 client classes. Game and mod dependencies are local `compileOnly` inputs and stay outside the JAR. Building requires the Controlify API. Players can run Jagger without Controlify.

For a fresh checkout, collect the following files in one directory.

- `fabric-api-0.159.0+26.2.jar` for compilation. Players can keep newer compatible versions for the same Minecraft release.
- [HiOre 2.0](https://github.com/McooServers/HiOre/releases/tag/v26.70.98%2B26.2) (`hiore2.0-26.70.98+26.2.jar`). Install one version of HiOre in the game.
- `flymetothemcoo-26.76.147+26.2.jar` and legacy PR build `flymetothemcoo-26.69.135+26.2.jar`. Matching `-standalone.jar` or `flymetothemcoo-api-<version>.jar` files also work. The two APIs compile separately. Install only one FlyMe build in the game.
- A [Controlify](https://github.com/isXander/Controlify) JAR with `controlify` and `26.2` in its filename and internal version `4.1.0+mc26.2`.

Run `python tools/prepare.py "<path to .minecraft>" "<dependency directory>"` with Python 3. This targets `versions/26.2-Fabric 0.19.3` on Windows x64 and extracts both APIs. Add `--test-assets` to copy local assets and generate test packs.

With Git, Node.js and npm installed, run `./tools/prepare-ui.ps1` once at the repository root. It prepares the matching HiOre Vue compiler and locked dependencies in `.sandbox`. Gradle compiles `src/main/vue/ControlPanel.vue` to Java. Players do not need Node.js.

Once the workspace is ready, run the following in PowerShell.

```powershell
$env:GRADLE_USER_HOME = Join-Path (Get-Location) '.sandbox/gradle'
.\gradlew.bat --no-daemon --max-workers 2 clean build
```

With Gradle 9.9.3 installed and dependencies cached, you can also use `gradle --offline --no-daemon --max-workers 2 clean build`. Output goes to `build/libs`. The `controllerTest`, `settingsTest`, `curveTest`, `roadTest`, `roadGripTest`, `wheelTest`, and `padTest` tasks run standalone assertions without a JUnit engine. `verifyMod` checks the JAR.

</details>

<details>
<summary>Source map for contributors</summary>

Start in `src/main/java/dev/mcoo/aerobatics`. The original package name preserves compatibility with Fabric entry points, mixins, and local replay tools.

| Area | Entry points |
| --- | --- |
| Default keys and settings order | `input/VehicleBindings`. Controls use names, but older probes depend on the order of `all` |
| Controller actions and input layers | `integration/ControlifyCompat.Action`. Lowercase enum names are persistent IDs. Check translations and default mappings together |
| Flight | `integration/FlightProvider` manages control, mouse input, and the camera. Each tick it passes a `FlightFrame` to `AircraftControls`, `HelicopterControls`, or `SpaceshipControls` in `control/` |
| Driving | `integration/GroundProvider` connects to FlyMe. `control/RoadControl` handles assists and gears. `integration/GroundCamera` handles the camera |
| Settings, bindings, and garage | `src/main/vue/ControlPanel.vue` defines the classic and garage layouts. `ui/VisionLayout` and `ui/VisionMotion` handle the HUD layout and window controls. `ui/HiOreHub` registers the launcher and transparent SVG. `ui/AerobaticsScreen` handles navigation and saving. See `FlightPage`, `GroundPage`, `CameraPage`, `GaragePage` and `BindingEditor` for controls |
| HUD and reticle | `ui/FlightHud` and `ui/RacingHud` read controller snapshots |
| Settings compatibility | `config/Settings` holds current values, `RoadSetup` maps legacy vehicle fields, and `SettingsStore` handles persistence. Run `settingsTest` after changes |
| FlyMe compatibility | `integration/FlyMeCapabilities` detects features. Keep legacy PR signatures in `PreviewApi` under `src/preview` |

</details>


---

**Mcoo Series**: [One Mcoo in Time](https://github.com/RSEGordon/One-Mcoo-in-Time) · [Clair de Mcoo](https://github.com/RSEGordon/Clair-de-Mcoo) · [Clair de Mcoo: Sillage](https://github.com/RSEGordon/Clair-de-Mcoo-Sillage) · **Mcoo Like Jagger**

[GPL-3.0-only](LICENSE) · RSEGordon

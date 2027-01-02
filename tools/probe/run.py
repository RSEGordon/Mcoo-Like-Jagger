"""Run only the bundled, invisible in-process MC test harness. No launcher or OS input."""
from pathlib import Path
import io, json, os, re, shutil, subprocess, sys, time, zipfile

root = Path(__file__).resolve().parents[2]
lab = root/'.sandbox'
template = lab/'game'
public_packs = Path(os.getenv('LAB_PACKS', lab/'deps/public-example-packs.zip'))
custom_vehicle_pack = os.getenv('LAB_VEHICLE_PACK')
jdk = Path(os.environ['JAVA_HOME'])
runtime = lab/'runtime'
# Keep the test runtime separate from all launchers and IDE processes.
for subdir in ('bin','lib','conf','legal'):
    if not (runtime/subdir).exists():
        shutil.copytree(jdk/subdir,runtime/subdir)
launcher = runtime/'bin/AeroLab.exe'
if not launcher.exists():
    shutil.copyfile(runtime/'bin/java.exe',launcher)

def has_aero(host):
    status = 'dev/flymetothemcoo/api/AeroStatus.class'
    with zipfile.ZipFile(host) as jar:
        if status in jar.namelist():
            return True
        for name in jar.namelist():
            if name.startswith('META-INF/jars/flymetothemcoo-api-') and name.endswith('.jar'):
                with zipfile.ZipFile(io.BytesIO(jar.read(name))) as api:
                    return status in api.namelist()
    return False

def stage_airframe(archive, loop):
    # The generated legacy fixture infers a sightseeing wing which stalls
    # inverted. For sustained aerobatics use FlyMe's actual AEROBATIC preset.
    with zipfile.ZipFile(archive) as src:
        files = {n: src.read(n) for n in src.namelist()}
    aircraft = json.loads(files['vehicle.json'])
    aircraft['physics'] = {'aero': {'profile': 'AEROBATIC'}}
    if loop:
        aircraft['properties']['engineSpeed'] = .07
    files['vehicle.json'] = json.dumps(aircraft).encode()
    with zipfile.ZipFile(archive, 'w', zipfile.ZIP_DEFLATED) as dst:
        for name, data in files.items():
            dst.writestr(name, data)
    print('Lab airframe: AEROBATIC, engineSpeed', aircraft['properties']['engineSpeed'], flush=True)

for profile in sys.argv[1:]:
    if not re.fullmatch('[a-z_]+',profile):
        raise ValueError(profile)
    name = f'{profile}-{time.time_ns()//1000000}'
    game = lab/'runs'/name
    game.mkdir(parents=True)
    host = profile in ('legacy_host', 'baseline_host')
    guest = profile in ('legacy_guest', 'baseline_guest')
    legacy = host or guest
    shutil.copytree(template/'mods',game/'mods',
                    ignore=shutil.ignore_patterns('fabric-api-*.jar','flymetothemcoo-*.jar','hiore*.jar'))
    active_fly = os.getenv('LAB_CAMERA_FLY', '9')
    if profile in ('jet','reheat','legacy_jet','official_tune'):
        active_fly = '9'
    api_version = {'5': '0.160.0', '6': '0.161.0', '7': '0.161.0', '8': '0.161.0', '9': '0.161.0'}.get(active_fly, '0.159.0') if not legacy else '0.159.0'
    api_version = os.getenv('LAB_FABRIC_API', api_version)
    fabric_api = (lab/'deps' if api_version == '0.161.0' else template/'mods')/f'fabric-api-{api_version}+26.2.jar'
    if os.getenv('LAB_FABRIC_API_JAR'):
        fabric_api = Path(os.environ['LAB_FABRIC_API_JAR'])
        with zipfile.ZipFile(fabric_api) as jar:
            if json.loads(jar.read('fabric.mod.json'))['id'] != 'fabric-api':
                raise ValueError('Expected the Fabric API jar')
    shutil.copyfile(fabric_api,game/'mods'/fabric_api.name)
    if profile == 'baseline_host':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.aerobatics.2-standalone.jar'
    elif host:
        fly = lab/'deps/flymetothemcoo-26.35.67+26.2.jar'
    elif profile == 'baseline_guest' or os.getenv('LAB_CAMERA_FLY') == '4':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.aerobatics.2.camera.1-standalone.jar'
    elif profile == 'official_tune':
        fly = lab/'fly-official-40380e0/flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.67.133+26.2-standalone.jar'
    elif profile in ('pedals','workshop','workshop_awd','gravel_stock') or (
            active_fly == '9' and os.getenv('LAB_OFFICIAL','1')=='1'
            and profile not in ('garage_tune','garage_plain','drivetrain','road_tune','mustang_old')):
        fly = lab/'deps/flymetothemcoo-26.76.147+26.2.jar'
    elif active_fly == '9':
        fly = lab/'deps/flymetothemcoo-26.69.135+26.2.jar'
        if profile == 'mustang_old':
            fly = root/'dist/fly-26.57.105/flymetothemcoo-26.57.105+26.2.jar'
    elif active_fly == '8':
        fly = template/'mods/flymetothemcoo-26.48.99+26.2-standalone.jar'
    elif active_fly == '7':
        fly = lab/'fly-main-integration/flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.43.80+26.2-standalone.jar'
    elif active_fly == '6':
        fly = lab/'fly-spaceship/flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.43.79+26.2.droplet.1-standalone.jar'
    elif active_fly == '5':
        fly = template/'mods/flymetothemcoo-26.40.74+26.2.jar'
    elif os.getenv('LAB_CAMERA_FLY') == '3':
        fly = template/'mods/flymetothemcoo-26.38.71+26.2-standalone.jar'
    elif os.getenv('LAB_CAMERA_FLY') == '2':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.aerobatics.2-standalone.jar'
    elif os.getenv('LAB_CAMERA_FLY') == '1':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.camera.1-standalone.jar'
    else:
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.jar'
    surface = profile in ('gravel','sand','gravel_stock','gravel_native','sand_native','gravel_raw','sand_raw')
    spin_only = os.getenv('LAB_SPIN_ONLY') == '1'
    turning = profile.startswith(('grip_', 'spin_', 'turn_', 'brake_turn')) or bool(custom_vehicle_pack)
    spin_pr = os.getenv('LAB_SPIN_PR') if turning or profile in ('plane_pad','droplet_pad','spin','power_drift','handbrake_drift','pedals','race_hud','wheel_assists','road_pad','drift','countersteer') else None
    if spin_pr:
        fly = Path(spin_pr)
    elif spin_only and profile in ('spin','power_drift','handbrake_drift','pedals'):
        fly = lab/'spin/flymetothemcoo-26.70.137+26.2-spin-only-lab.jar'
    elif surface and profile != 'gravel_stock':
        fly = lab/'spin/flymetothemcoo-26.70.137+26.2-surface-lab.jar'
    if profile in ('bank_look','plane_feel','body_loop','heli_feel','heli_roll','heli_rescue','heli_collective','heli_pad') and os.getenv('LAB_CAMERA_MODS'):
        mods = Path(os.environ['LAB_CAMERA_MODS'])
        fly, = mods.glob('flymetothemcoo-26.*.jar')
    if (profile.startswith('ship_') or profile in ('starship','droplet_pad')) and os.getenv('LAB_SHIP_FLY'):
        fly = Path(os.environ['LAB_SHIP_FLY'])
    fly = Path(os.getenv('LAB_FLY', fly))
    hiore = Path(os.getenv('LAB_HIORE', lab/'deps/hiore2.0-26.70.98+26.2.jar'))
    with zipfile.ZipFile(hiore) as jar:
        if json.loads(jar.read('fabric.mod.json'))['id'] != 'hiore':
            raise ValueError(f'Wrong HiOre jar: {hiore}')
    shutil.copyfile(hiore,game/'mods'/hiore.name)
    if profile == 'hub' and os.getenv('LAB_CLAIR'):
        clair = Path(os.environ['LAB_CLAIR'])
        with zipfile.ZipFile(clair) as jar:
            if json.loads(jar.read('fabric.mod.json'))['id'] != 'clair_de_mcoo':
                raise ValueError('Expected the Clair de Mcoo jar')
        shutil.copyfile(clair, game/'mods'/clair.name)
    print('Dependencies:',fly.name,hiore.name,flush=True)
    shutil.copyfile(fly,game/'mods'/fly.name)
    shutil.copytree(template/'config',game/'config')
    if profile in ('inverted_ship', 'inverted_plane'):
        # Keep the originals read-only. Dimensions and mesh reference points in
        # InvertedCheck are specific to these two revisions.
        name_in_pack = 't65_starship_v1.1.2.zip' if profile == 'inverted_ship' else 'skylark_s1_v5.0.8.zip'
        source = Path(os.environ['LAB_AIR_PACKS'])/name_in_pack
        shutil.copyfile(source, game/'config/flymetothemcoo/packs'/source.name)
        print('Lab pack:', source.name, flush=True)
    if profile in ('plane_feel', 'body_loop') and has_aero(fly):
        stage_airframe(game/'config/flymetothemcoo/packs/airplane.zip', profile == 'body_loop')
    drift_spin = os.getenv('LAB_DRIFT_SPIN', 'true' if profile == 'spin' or profile.startswith('spin_') else '')
    if drift_spin in ('true', 'false'):
        (game/'config/flymetothemcoo/server.json').write_text(json.dumps({'driftSpin': drift_spin == 'true'}))
    if custom_vehicle_pack:
        vehicle = game/'config/flymetothemcoo/packs'/Path(custom_vehicle_pack).name
        shutil.copyfile(custom_vehicle_pack, vehicle)
    elif turning or profile in ('pedals','workshop','workshop_awd','spin','power_drift','handbrake_drift','race_hud','wheel_assists','countersteer') or surface:
        with zipfile.ZipFile(public_packs) as packs:
            pack_name, = [n for n in packs.namelist() if '野马65' in n and n.endswith('.zip')]
            vehicle = game/'config/flymetothemcoo/packs'/Path(pack_name).name
            data = packs.read(pack_name)
            if profile in ('workshop_awd', 'spin_fwd', 'spin_awd'):
                # Only mutate the disposable test instance, never the distributed pack.
                layout = b'"layout": "FWD"' if profile == 'spin_fwd' else b'"layout": "AWD", "front_torque_ratio": 0.45'
                if profile.startswith('spin_'):
                    with zipfile.ZipFile(io.BytesIO(data)) as src:
                        original = json.loads(src.read('manifest.json'))['version']
                    prefix, patch = original.rsplit('.',1)
                    revision = f'{prefix}.{int(patch)+1}'
                    if not vehicle.name.endswith(f'_v{original}.zip'):
                        raise ValueError('Mustang filename and metadata disagree')
                    vehicle = vehicle.with_name(vehicle.name.replace(f'_v{original}.zip',f'_v{revision}.zip'))
                with zipfile.ZipFile(io.BytesIO(data)) as src, zipfile.ZipFile(vehicle,'w') as dst:
                    for name_in_pack in src.namelist():
                        value = src.read(name_in_pack)
                        if name_in_pack == 'vehicle.jsonc':
                            if value.count(b'"layout": "RWD"') != 1: raise ValueError('expected stock RWD Mustang')
                            value = value.replace(b'"layout": "RWD"', layout)
                        if name_in_pack == 'manifest.json' and profile.startswith('spin_'):
                            manifest = json.loads(value)
                            manifest['version']=revision
                            value=json.dumps(manifest,ensure_ascii=False).encode('utf8')
                        dst.writestr(name_in_pack,value)
            else:
                vehicle.write_bytes(data)
    if profile=='official_tune':
        for pack in (root/'dist/official-2.5/packs').glob('*.zip'):
            shutil.copy(pack,game/'config/flymetothemcoo/packs')
    if profile in ('drivetrain','garage_tune','garage_plain'):
        for pack in (root/'dist/drivetrain/packs').glob('*.zip'):
            shutil.copy(pack,game/'config/flymetothemcoo/packs')
    if profile == 'legacy_jet':
        with zipfile.ZipFile(next((root/'dist/fly-26.50.100/packs').glob('*1.0.1.zip'))) as z:
            files = {n:z.read(n) for n in z.namelist()}
        key = 'models/e500_silver.bbmodel'
        model = json.loads(files[key])
        del model['meta']['fly_exhausts']
        files[key] = json.dumps(model).encode()
        with zipfile.ZipFile(game/'config/flymetothemcoo/packs/eclipse.zip','w',zipfile.ZIP_DEFLATED) as z:
            for n,data in files.items(): z.writestr(n,data)
    if profile in ('jet','reheat'):
        for pack in (root/'dist/fly-26.50.100/packs').glob('*.zip'):
            shutil.copy(pack,game/'config/flymetothemcoo/packs')
    if profile.startswith('ship_gap') or profile in ('droplet', 'droplet_speed', 'droplet_pad', 'camera_roll','starship','ship_coast','ship_fallback','reticle'):
        destination = game/'config/flymetothemcoo/packs/droplet.zip'
        if os.getenv('LAB_PUBLIC_DROPLET') == '1':
            with zipfile.ZipFile(public_packs) as packs:
                droplet, = [n for n in packs.namelist() if '水滴' in n and n.endswith('.zip')]
                destination.write_bytes(packs.read(droplet))
                print('Lab pack:', droplet, flush=True)
        else:
            shutil.copyfile(lab/'packs/droplet.zip', destination)
    if profile in ('seat', 'burnout', 'road_camera', 'mustang', 'mustang_old', 'counter'):
        shutil.copyfile(lab/'packs/race-seat.zip',game/'config/flymetothemcoo/packs/race-seat.zip')
    if profile in ('heli_collective','heli_pad'):
        (game/'config/flymetothemcoo/client.json').write_text(json.dumps({'hudCorner':'BOTTOM_LEFT'}))
    if profile in ('wheels','burnout'):
        (game/'config/flymetothemcoo/client.json').write_text(json.dumps({'wheelSteering': True}))
    old_garage = profile in ('garage_tune','garage_plain') and not (root/'dist/drivetrain/packs').exists()
    if old_garage or profile in ('wheels','drift','road_pad','weather','road_tune'):
        packs = game/'config/flymetothemcoo/packs'
        with zipfile.ZipFile(packs/'airplane.zip') as pack:
            assets = {name: pack.read(name) for name in pack.namelist()}
        definition = json.loads(assets['vehicle.json'])
        manifest = json.loads(assets['manifest.json'])
        definition.pop('flight_profile')
        definition.update(type='GROUND', id='aerobatics:car', ground={'profile': 'STREET', 'wheelbase': 2.6})
        if old_garage:
            definition['id'] = 'jurassic_park_jeep:jurassic_park_jeep'
            definition['ground'].update(drivetrain='AWD', front_torque_ratio=.45, lsd_accel=.4, lsd_coast=.2)
            manifest['pack_id'] = 'jurassic_park_jeep'
        manifest.update(vehicle_type='GROUND', name='Test car')
        assets['manifest.json'] = json.dumps(manifest)
        assets['vehicle.json'] = json.dumps(definition)
        with zipfile.ZipFile(packs/'car.zip', 'w', zipfile.ZIP_DEFLATED) as pack:
            for entry, data in assets.items():
                pack.writestr(entry, data)
    if profile == 'camera_offsets':
        fixture = game/'config/flymetothemcoo/packs/helicopter.zip'
        with zipfile.ZipFile(fixture) as pack:
            assets = {name: pack.read(name) for name in pack.namelist()}
        definition = json.loads(assets['vehicle.json'])
        definition['passengerPositions'][0][0]['x'] = 1.25
        assets['vehicle.json'] = json.dumps(definition)
        with zipfile.ZipFile(fixture, 'w', zipfile.ZIP_DEFLATED) as pack:
            for entry, data in assets.items():
                pack.writestr(entry, data)
    (game/'.aero-test-only').touch()
    with zipfile.ZipFile(game/'mods/aero_lab.jar') as z:
        assert 'lab/mixin/Hidden.class' in z.namelist() and 'lab/mixin/NoCursor.class' in z.namelist()
        assert json.loads(z.read('lab.mixins.json'))['required']
    if profile not in ('baseline','seat','burnout','jet','reheat','legacy_jet','garage_plain','gravel_native','sand_native','gravel_raw','sand_raw') and not host:
        addon = os.getenv('LAB_ADDON_VERSION') or re.search(
            r"^version = '([^']+)'", (root/'build.gradle').read_text(encoding='utf-8'), re.M)[1]
        shutil.copyfile(root/'build/libs'/f'mcoo-like-jagger-{addon}.jar',game/'mods/mcoo-like-jagger.jar')
    if profile=='ui' and os.getenv('LAB_RELOAD')=='1':
        prev = sorted((lab/'runs').glob('lifecycle-*/config/mcoo_like_jagger.json'))[-1]
        shutil.copyfile(prev,game/'config/mcoo_like_jagger.json')
    if profile in ('pad', 'plane_pad', 'droplet_pad', 'road_pad', 'heli_pad'):
        hardware_guard = lab/'aero_lab_pad.jar'
        if not hardware_guard.is_file(): raise FileNotFoundError('Missing hardware isolation probe')
        shutil.copyfile(hardware_guard,game/'mods'/hardware_guard.name)
        for pattern in ('*yet_another_config_lib*.jar', 'mixinextras-fabric-0.5.5.jar'):
            path, = (lab/'fa').glob(pattern)
            shutil.copyfile(path,game/'mods'/path.name)
        path, = (lab/'pad').glob('*controlify*.jar')
        shutil.copyfile(path,game/'mods/controlify.jar')
    if os.getenv('LAB_FA')=='1':
        for path in (lab/'fa').glob('*.jar'):
            shutil.copyfile(path,game/'mods'/path.name)
        hud = game/'config/flightassistant'
        hud.mkdir(exist_ok=True)
        (hud/'displays.json5').write_text('{"notFlyingNoElytra":{"showAttitude":"HORIZON_AND_LADDER"}}')
    w, h = (int(v) for v in os.getenv('LAB_SIZE','854x480' if legacy else '1280x768').split('x'))
    distance = int(os.getenv('LAB_DISTANCE', '4'))
    simulation = int(os.getenv('LAB_SIMULATION_DISTANCE', '5'))
    if not 2 <= distance <= 32 or not 5 <= simulation <= 32:
        raise ValueError('LAB_DISTANCE must be 2..32 and LAB_SIMULATION_DISTANCE must be 5..32')
    # MC 26.2 applies Fancy (16/12) on first launch unless the preset is
    # explicitly Custom. Keep the requested distances in the disposable client.
    (game/'options.txt').write_text(f'''version:4903
fullscreen:false
onboardAccessibility:false
tutorialStep:none
skipMultiplayerWarning:true
lang:{os.getenv('LAB_LANG','zh_cn')}
pauseOnLostFocus:false
graphicsPreset:"custom"
renderDistance:{distance}
simulationDistance:{simulation}
maxFps:{20 if legacy else 30}
enableVsync:false
soundCategory_master:0.0
guiScale:2
overrideWidth:{w}
overrideHeight:{h}
''')
    (game/'offline.hosts').write_text('127.0.0.1 localhost\n')
    env = {k:v for k,v in os.environ.items() if k.upper() in {
        'WINDIR','SYSTEMROOT','SYSTEMDRIVE','COMSPEC','PATH','PATHEXT','PROCESSOR_ARCHITECTURE','NUMBER_OF_PROCESSORS'}}
    env.update(ALSOFT_DRIVERS='null',TEMP=str(lab/'temp'),TMP=str(lab/'temp'),
               APPDATA=str(game),LOCALAPPDATA=str(game),USERPROFILE=str(lab/'home'))
    cpus = int(os.getenv('LAB_CPUS', '3'))
    if not 2 <= cpus <= 8:
        raise ValueError('LAB_CPUS must be between 2 and 8')
    heap = int(os.getenv('LAB_HEAP_MB', '2304'))
    if not 2048 <= heap <= 6144:
        raise ValueError('LAB_HEAP_MB must be between 2048 and 6144')
    command = [str(launcher),'-Xms384m',f'-Xmx{heap}m',f'-XX:ActiveProcessorCount={cpus}',
        '-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8',
        '-Djava.awt.headless=true','-Djava.net.useSystemProxies=false','-Djdk.net.hosts.file='+str(game/'offline.hosts'),
        '-Duser.home='+str(lab/'home'),'-Djava.io.tmpdir='+str(lab/'temp'),
        '-Dorg.lwjgl.system.SharedLibraryExtractPath='+str(lab/'temp/natives'),
        '-Dlab.vehicle='+os.getenv('LAB_VEHICLE','ford_mustang_65:mustang_65'),
        '--enable-native-access=ALL-UNNAMED','-Dflymetothemcoo.devHooks=true','-Dlab.profile='+profile,
        '-Dlab.exchange='+os.getenv('LAB_EXCHANGE',''), '-Dlab.ice='+os.getenv('LAB_ICE','false'),
        '-Dlab.record='+os.getenv('LAB_RECORD','false'),f'-Dlab.distance={distance}',f'-Dlab.simulation={simulation}',
        '-cp',str(lab/'lib/*'),'net.fabricmc.loader.impl.launch.knot.KnotClient',
        '--username','AeroGuest' if guest else 'AeroLab','--uuid','f0a1ddc4-29fa-3027-a128-c46d3cbe90d3' if guest else '992755df-aee7-41b6-b911-30289781b9ee',
        '--accessToken','0','--version','26.2','--gameDir',str(game),'--assetsDir',str(lab/'assets'),
        '--assetIndex','32','--width',str(w),'--height',str(h),'--disableMultiplayer','--disableChat']
    if legacy:
        if not os.getenv('LAB_EXCHANGE'):
            raise ValueError('Use legacy.py for the isolated loopback pair')
        command.remove('--disableMultiplayer')
    if os.getenv('LAB_TIMING') == '1':
        command[1:1] = ['-Dlab.timing=true','-Xlog:gc,safepoint:file=timing.log:time,uptime,level,tags']
    if profile in ('inverted_ship', 'inverted_plane') and os.getenv('LAB_INVERTED_BASELINE') == '1':
        command[1:1] = ['-Dlab.invertedBaseline=true']
    if os.getenv('LAB_ZGC') == '1':
        command[1:1] = ['-XX:+UseZGC']
    print('Run:',name,flush=True)
    log = game/'client.log'
    with log.open('w',encoding='utf-8') as dest:
        proc = subprocess.Popen(command,cwd=game,env=env,stdout=dest,stderr=subprocess.STDOUT,
            stdin=subprocess.DEVNULL,creationflags=subprocess.CREATE_NO_WINDOW|subprocess.BELOW_NORMAL_PRIORITY_CLASS)
        print('Lab PID', proc.pid,flush=True)
        try:
            code = proc.wait(timeout=195)
        except subprocess.TimeoutExpired:
            proc.terminate()
            proc.wait()
            raise
    out = log.read_text(encoding='utf-8',errors='replace')
    print('Lab exit',code,flush=True)
    print('\n'.join(l for l in out.splitlines() if '[LAB]' in l)[-1600:],flush=True)
    if (code or f'[LAB] complete {profile}' not in out or '[LAB] FAILED' in out
            or 'GLFW_VISIBLE=0' not in out or '[LAB] world loaded, virtual focus=true' not in out):
        print(out[-3500:],flush=True)
        raise SystemExit(1)

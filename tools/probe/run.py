"""Run only the bundled, invisible in-process MC test harness. No launcher or OS input."""
from pathlib import Path
import json, os, re, shutil, subprocess, sys, time, zipfile

root = Path(__file__).resolve().parents[2]
lab = root/'.sandbox'
template = lab/'game'
jdk = Path(os.environ['JAVA_HOME'])
runtime = lab/'runtime'
# Keep the test runtime separate from all launchers and IDE processes.
for subdir in ('bin','lib','conf','legal'):
    if not (runtime/subdir).exists():
        shutil.copytree(jdk/subdir,runtime/subdir)
launcher = runtime/'bin/AeroLab.exe'
if not launcher.exists():
    shutil.copyfile(runtime/'bin/java.exe',launcher)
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
                    ignore=shutil.ignore_patterns('fabric-api-*.jar','flymetothemcoo-*.jar'))
    active_fly = os.getenv('LAB_CAMERA_FLY')
    if profile in ('jet','reheat','legacy_jet','official_tune'):
        active_fly = '9'
    api_version = {'5': '0.160.0', '6': '0.161.0', '7': '0.161.0', '8': '0.161.0', '9': '0.161.0'}.get(active_fly, '0.159.0') if not legacy else '0.159.0'
    api_version = os.getenv('LAB_FABRIC_API', api_version)
    fabric_api = (lab/'deps' if api_version == '0.161.0' else template/'mods')/f'fabric-api-{api_version}+26.2.jar'
    shutil.copyfile(fabric_api,game/'mods'/fabric_api.name)
    if profile == 'baseline_host':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.aerobatics.2-standalone.jar'
    elif host:
        fly = lab/'deps/flymetothemcoo-26.35.67+26.2.jar'
    elif profile == 'baseline_guest' or os.getenv('LAB_CAMERA_FLY') == '4':
        fly = template/'mods/flymetothemcoo-26.37.69+26.2.aerobatics.2.camera.1-standalone.jar'
    elif profile=='official_tune' or active_fly == '9' and os.getenv('LAB_OFFICIAL')=='1':
        fly = lab/'fly-official-40380e0/flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.67.133+26.2-standalone.jar'
    elif active_fly == '9':
        fly = lab/'fly-tuning/flymetothemcoo-adapter-262/build/libs/flymetothemcoo-26.69.135+26.2-standalone.jar'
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
    shutil.copyfile(fly,game/'mods'/fly.name)
    shutil.copytree(template/'config',game/'config')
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
    if profile in ('droplet', 'droplet_speed', 'droplet_pad', 'camera_roll','starship','reticle'):
        shutil.copyfile(lab/'packs/droplet.zip', game/'config/flymetothemcoo/packs/droplet.zip')
    if profile in ('seat', 'burnout', 'road_camera', 'mustang', 'mustang_old', 'counter','race_hud'):
        shutil.copyfile(lab/'packs/race-seat.zip',game/'config/flymetothemcoo/packs/race-seat.zip')
    if profile in ('heli_collective','heli_pad'):
        (game/'config/flymetothemcoo/client.json').write_text(json.dumps({'hudCorner':'BOTTOM_LEFT'}))
    if profile in ('wheels','burnout'):
        (game/'config/flymetothemcoo/client.json').write_text(json.dumps({'wheelSteering': True}))
    if profile in ('wheels','drift','road_pad','weather','road_tune'):
        packs = game/'config/flymetothemcoo/packs'
        with zipfile.ZipFile(packs/'airplane.zip') as pack:
            assets = {name: pack.read(name) for name in pack.namelist()}
        definition = json.loads(assets['vehicle.json'])
        manifest = json.loads(assets['manifest.json'])
        definition.pop('flight_profile')
        definition.update(type='GROUND', id='aerobatics:car', ground={'profile': 'STREET', 'wheelbase': 2.6})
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
    if profile not in ('baseline','seat','burnout','jet','reheat','legacy_jet','garage_plain') and not host:
        addon = os.getenv('LAB_ADDON_VERSION') or re.search(
            r"^version = '([^']+)'", (root/'build.gradle').read_text(encoding='utf-8'), re.M)[1]
        shutil.copyfile(root/'build/libs'/f'mcoo-like-jagger-{addon}.jar',game/'mods/mcoo-like-jagger.jar')
    if profile=='ui' and os.getenv('LAB_RELOAD')=='1':
        prev = sorted((lab/'runs').glob('lifecycle-*/config/mcoo_like_jagger.json'))[-1]
        shutil.copyfile(prev,game/'config/mcoo_like_jagger.json')
    if profile in ('pad', 'droplet_pad', 'road_pad', 'heli_pad'):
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
    (game/'options.txt').write_text(f'''version:4900
fullscreen:false
onboardAccessibility:false
tutorialStep:none
skipMultiplayerWarning:true
lang:zh_cn
pauseOnLostFocus:false
renderDistance:4
simulationDistance:5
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
    command = [str(launcher),'-Xms384m','-Xmx2304m','-XX:ActiveProcessorCount=3',
        '-Dstdout.encoding=UTF-8','-Dstderr.encoding=UTF-8',
        '-Djava.awt.headless=true','-Djava.net.useSystemProxies=false','-Djdk.net.hosts.file='+str(game/'offline.hosts'),
        '-Duser.home='+str(lab/'home'),'-Djava.io.tmpdir='+str(lab/'temp'),
        '-Dorg.lwjgl.system.SharedLibraryExtractPath='+str(lab/'temp/natives'),
        '--enable-native-access=ALL-UNNAMED','-Dflymetothemcoo.devHooks=true','-Dlab.profile='+profile,
        '-Dlab.exchange='+os.getenv('LAB_EXCHANGE',''), '-Dlab.ice='+os.getenv('LAB_ICE','false'),
        '-Dlab.record='+os.getenv('LAB_RECORD','false'),
        '-cp',str(lab/'lib/*'),'net.fabricmc.loader.impl.launch.knot.KnotClient',
        '--username','AeroGuest' if guest else 'AeroLab','--uuid','f0a1ddc4-29fa-3027-a128-c46d3cbe90d3' if guest else '992755df-aee7-41b6-b911-30289781b9ee',
        '--accessToken','0','--version','26.2','--gameDir',str(game),'--assetsDir',str(lab/'assets'),
        '--assetIndex','32','--width',str(w),'--height',str(h),'--disableMultiplayer','--disableChat']
    if legacy:
        if not os.getenv('LAB_EXCHANGE'):
            raise ValueError('Use legacy.py for the isolated loopback pair')
        command.remove('--disableMultiplayer')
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
    if code or '[LAB] complete' not in out or '[LAB] FAILED' in out or 'GLFW_VISIBLE=0' not in out:
        print(out[-3500:],flush=True)
        raise SystemExit(1)

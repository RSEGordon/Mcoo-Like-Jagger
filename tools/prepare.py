"""Build an offline class path from a local MC installation. Never read launcher accounts or saves."""
import hashlib, json, shutil, sys, zipfile, subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
sandbox = root / '.sandbox'
if len(sys.argv) < 3:
    raise SystemExit('Usage: python tools/prepare.py <.minecraft> <directory of required mods> [--test-assets]')
mc = Path(sys.argv[1])
mods = Path(sys.argv[2])
version = mc / 'versions' / '26.2-Fabric 0.19.3'
deps = sandbox / 'deps'
game = sandbox / 'game'
lib = sandbox / 'lib'
fabric_version = '0.159.0+26.2'
fabric_jar = f'fabric-api-{fabric_version}.jar'
hiore_version = '26.70.98+26.2'
hiore_jar = f'hiore2.0-{hiore_version}.jar'
fabric = sandbox / 'fabric' / fabric_version
for directory in [lib, fabric, game/'mods', deps, sandbox/'home', sandbox/'temp']:
    directory.mkdir(parents=True, exist_ok=True)

def stage(src, dst, sha1=None):
    if dst.is_dir():
        dst = dst / src.name
    dst.parent.mkdir(parents=True, exist_ok=True)
    if not dst.is_file() or dst.stat().st_size != src.stat().st_size or (not sha1 and src.read_bytes() != dst.read_bytes()):
        shutil.copyfile(src, dst)
    if sha1 and hashlib.sha1(dst.read_bytes()).hexdigest() != sha1:
        raise ValueError(f'Incorrect SHA-1 for {src.name}')

meta = json.loads((version/(version.name+'.json')).read_text(encoding='utf-8-sig'))
for entry in meta['libraries']:
    parts = entry['name'].split(':')
    if entry.get('rules') and not any(r['action'] == 'allow' and r.get('os',{}).get('name','windows') == 'windows' for r in entry['rules']):
        continue
    if len(parts)>3 and parts[3].startswith('natives-') and parts[3] != 'natives-windows':
        continue
    artifact = entry.get('downloads', {}).get('artifact', {})
    relative = artifact.get('path') or '/'.join([parts[0].replace('.','/'),*parts[1:3],'-'.join(parts[1:])+'.jar'])
    src = mc / 'libraries' / relative
    stage(src,lib,artifact.get('sha1',entry.get('sha1')))
stage(version/(version.name+'.jar'),lib/'minecraft-26.2.jar',meta['downloads']['client']['sha1'])
mixinextras = 'mixinextras-fabric-0.5.4.jar'
with zipfile.ZipFile(lib/'fabric-loader-0.19.3.jar') as loader:
    (deps/mixinextras).write_bytes(loader.read('META-INF/jars/'+mixinextras))
for name in (fabric_jar, hiore_jar):
    for source in (mods, version/'mods'):
        if (source/name).is_file() and source.resolve() != deps.resolve():
            stage(source/name, deps)
            break
    if not (deps/name).is_file():
        raise FileNotFoundError(f'Provide {name} for the 26.2 client build')
    if name == fabric_jar:
        stage(deps/name, game/'mods')
with zipfile.ZipFile(deps/hiore_jar) as z:
    metadata = json.loads(z.read('fabric.mod.json'))
    if (metadata['id'], metadata['version']) != ('hiore', hiore_version):
        raise ValueError(f'Expected {hiore_jar}, found {metadata["id"]} {metadata["version"]}')
pad = sandbox/'pad'
pad.mkdir(exist_ok=True)
for source in (mods,version/'mods',pad):
    files = list(source.glob('*controlify*26.2*.jar'))
    if not files:
        continue
    with zipfile.ZipFile(files[0]) as z:
        if json.loads(z.read('fabric.mod.json'))['version'] != '4.1.0+mc26.2':
            continue
    if source != pad and not any(pad.glob('*controlify*.jar')):
        stage(files[0],pad/'controlify-api-4.1.0+mc26.2.jar')
    break
else:
    raise FileNotFoundError('Controlify 4.1.0+mc26.2 required at compile time only')
# Compile the main and preview bridges separately. Never install both hosts together.
for fly_version in ('26.76.147+26.2', '26.69.135+26.2'):
    api = f'flymetothemcoo-api-{fly_version}.jar'
    host = f'flymetothemcoo-{fly_version}'
    candidates = [mods/(host+suffix) for suffix in ('.jar', '-standalone.jar')]
    archive = next((p for p in candidates if p.is_file()), None)
    if archive is None:
        if (mods/api).is_file():
            stage(mods/api, deps/api)
        if not (deps/api).is_file():
            raise FileNotFoundError(f'Provide {api} or {host}.jar')
        continue
    with zipfile.ZipFile(archive) as z:
        metadata = json.loads(z.read('fabric.mod.json'))
        if (metadata['id'], metadata['version']) != ('flymetothemcoo', fly_version):
            raise ValueError(f'Expected {host}, found {metadata["id"]} {metadata["version"]}')
        (deps/api).write_bytes(z.read('META-INF/jars/'+api))
with zipfile.ZipFile(deps/fabric_jar) as z:
    metadata = json.loads(z.read('fabric.mod.json'))
    if (metadata['id'], metadata['version']) != ('fabric-api', fabric_version):
        raise ValueError(f'Expected {fabric_jar}, found {metadata["id"]} {metadata["version"]}')
    for jar in metadata['jars']:
        (fabric/Path(jar['file']).name).write_bytes(z.read(jar['file']))
if '--test-assets' not in sys.argv:
    print('Local compilation classpath prepared.')
    sys.exit(0)
subprocess.run([sys.executable,str(root/'tools/packs/generate.py')],check=True)
packs = game/'config/flymetothemcoo/packs'
packs.mkdir(parents=True,exist_ok=True)
for pack in (sandbox/'packs').glob('*.zip'):
    stage(pack,packs)
index = meta['assetIndex']
idx = Path('indexes')/(index['id']+'.json')
stage(mc/'assets'/idx, sandbox/'assets'/idx,index['sha1'])
objects = set(o['hash'] for o in json.loads((sandbox/'assets'/idx).read_text())['objects'].values())
for key in sorted(objects):
    path = Path('objects')/key[:2]/key
    stage(mc/'assets'/path, sandbox/'assets'/path)
print(f'Prepared {len(list(lib.glob("*.jar")))} libraries and {len(objects)} assets.')

"""Build a sandbox-only spin test host from the pinned FlyMe release and matching source."""
from pathlib import Path
import hashlib, io, os, subprocess, sys, tempfile, zipfile

root = Path(__file__).resolve().parents[2]
lab = root / '.sandbox'
release = lab / 'deps/flymetothemcoo-26.70.137+26.2.jar'
out = lab / 'spin'
out.mkdir(exist_ok=True)
sha = '76199fc14476b1aaba6460935f19b08076754564'
package = 'dev/flymetothemcoo/core/physics/'
src = 'flymetothemcoo-core/src/main/java/' + package
names = ['DriftDynamics', 'GroundPhysicsSolver']
standalone = '--spin-only' in sys.argv
if not standalone:
    names.append('GroundTerrainSample')
adapter = 'dev/flymetothemcoo/adapter262/server/'
runtime = 'flymetothemcoo-adapter-262/src/main/java/'+adapter+'VehicleGroundRuntime.java'
if hashlib.sha256(release.read_bytes()).hexdigest() != 'a6887682993ce7081476c83db3472a7ae9d2a8b748e98a9cf55a321c193916fa':
    raise SystemExit('Expected unmodified FlyMe 26.70.137+26.2 release')

def replace(source, entries):
    result = io.BytesIO()
    with zipfile.ZipFile(source) as original, zipfile.ZipFile(result, 'w') as target:
        for item in original.infolist():
            target.writestr(item, entries.pop(item.filename) if item.filename in entries else original.read(item))
    if entries:
        raise ValueError('Missing entries: ' + str(list(entries)))
    return result.getvalue()

with tempfile.TemporaryDirectory(dir=out) as folder:
    tmp = Path(folder)
    (tmp/src).mkdir(parents=True)
    sources = []
    for path in [src + name + '.java' for name in names] + ([] if standalone else [runtime]):
        (tmp/path).parent.mkdir(parents=True,exist_ok=True)
        (tmp/path).write_bytes(subprocess.check_output(['git','-C',sys.argv[1],'show',sha+':'+path]))
        sources.append(path)
    subprocess.run(['git','init','-q'],cwd=tmp,check=True)
    if not standalone:
        subprocess.run(['git','apply',root/'tools/probe/flyme-surface.patch'],cwd=tmp,check=True)
        assert 'looseDrag' in (tmp/src/'GroundTerrainSample.java').read_text(encoding='utf8')
    nested = 'META-INF/jars/flymetothemcoo-core-26.70.137+26.2.jar'
    with zipfile.ZipFile(release) as jar:
        core = tmp/'core.jar'
        core.write_bytes(jar.read(nested))
    jdk = Path(os.environ['JAVA_HOME'])/'bin'
    cp = os.pathsep.join(map(str,[tmp,core,release,lab/'deps/flymetothemcoo-api-26.70.137+26.2.jar',lab/'lib/*',lab/'fabric/0.159.0+26.2/*']))
    for variant in (['spin-only'] if standalone else ['surface','spin']):
        tests = []
        if variant.startswith('spin'):
            subprocess.run(['git','apply','--no-index',root/'tools/probe/flyme-spin.patch'],cwd=tmp,check=True)
            if standalone:
                solver = tmp/src/'GroundPhysicsSolver.java'
                original = solver.read_text(encoding='utf8')
                flag = 'Boolean.getBoolean("flymetothemcoo.driftSpin")'
                assert original.count(flag) == 1
                solver.write_text(original.replace(flag,'Boolean.parseBoolean(System.getProperty("flymetothemcoo.driftSpin", "true"))'),encoding='utf8')
            else:
                tests.append(root/'tools/probe/SpinRegression.java')
        subprocess.run([jdk/'javac','--release','25','-proc:none','-cp',cp,'-d',tmp,*sources,*tests],cwd=tmp,check=True)
        if tests:
            subprocess.run([jdk/'java','-ea','-cp',cp,package.replace('/','.')+'SpinRegression'],check=True)
        classes = {package+n+'.class': (tmp/(package+n+'.class')).read_bytes() for n in names if variant != 'surface' or n != 'DriftDynamics'}
        outer = {p.relative_to(tmp).as_posix():p.read_bytes() for p in (tmp/adapter).glob('VehicleGroundRuntime*.class')}
        assert standalone or adapter+'VehicleGroundRuntime.class' in outer
        (out/(release.stem+f'-{variant}-lab.jar')).write_bytes(replace(release,{nested:replace(core,classes),**outer}))

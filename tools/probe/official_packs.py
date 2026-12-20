"""Convert the four local PR test packs to FlyMe main 40380e0 without modifying inputs."""
from pathlib import Path
import json, re, zipfile

out = Path('dist/official-2.5/packs')
out.mkdir(parents=True, exist_ok=True)
for source in Path('dist/drivetrain/packs').glob('*.zip'):
    with zipfile.ZipFile(source) as z:
        manifest = json.loads(z.read('manifest.json'))
        entry = manifest['entry']
        text = z.read(entry).decode('utf-8-sig')
        fields = {}
        def take(match):
            fields[match[1]] = json.loads(match[2])
            return ''
        text = re.sub(r'(?m)^    "(drivetrain|lsd_accel|lsd_coast|front_torque_ratio)": ([^,\n]+),\r?\n',take,text)
        layout = fields.pop('drivetrain')
        assert layout in ('AWD','RWD','FWD') and {'lsd_accel','lsd_coast'} <= fields.keys()
        block = json.dumps(dict(layout=layout,**fields))
        text,count = re.subn(r'"ground"\s*:\s*\{',lambda m:m[0]+'\n    "drivetrain": '+block+',',text)
        assert count==1
        manifest['min_platform_version']='26.67.133+26.2'
        old=manifest['version']
        major,minor,patch=old.split('.')
        manifest['version']=f'{major}.{minor}.{int(patch)+1}'
        dest=out/source.name.replace(old,manifest['version'])
        with zipfile.ZipFile(dest,'w',zipfile.ZIP_DEFLATED) as w:
            for n in z.namelist():
                w.writestr(n,json.dumps(manifest,ensure_ascii=False,indent=2).encode() if n=='manifest.json' else text.encode() if n==entry else z.read(n))
        with zipfile.ZipFile(dest) as w:
            assert w.testzip() is None and all(w.read(n)==z.read(n) for n in z.namelist() if n not in ('manifest.json',entry))
        print(dest,block)

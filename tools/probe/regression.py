"""Serial, isolated in-game acceptance suite. Verify the tested client for each run."""
import hashlib
from pathlib import Path
import os
import re
import subprocess
import sys

root = Path(__file__).resolve().parents[2]
version = re.search(r"^version = '([^']+)'", (root/'build.gradle').read_text(encoding='utf8'), re.M)[1]
artifact = root/'build/libs'/f'mcoo-like-jagger-{version}.jar'
expected = hashlib.sha256(artifact.read_bytes()).hexdigest()
profiles = sys.argv[1:] or '''power_drift handbrake_drift spin workshop workshop_awd pedals
    plane_feel heli_collective starship key_priority race_hud ui ship_ui garage_tune
    road_tune road_pad heli_pad droplet_pad'''.split()
failed = []
print('Client SHA256:', expected, flush=True)
for profile in profiles:
    env = dict(os.environ, LAB_ADDON_VERSION=version, LAB_OFFICIAL='1', LAB_CAMERA_FLY='9')
    result = subprocess.run([sys.executable, '-X', 'utf8', 'tools/probe/run.py', profile], cwd=root,
                            env=env, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, encoding='utf8', errors='replace')
    match = re.search(r'^Run: ([a-z_]+-\d+)', result.stdout, re.M)
    ok = result.returncode == 0 and match is not None
    if ok:
        jar = root/'.sandbox/runs'/match[1]/'mods/mcoo-like-jagger.jar'
        ok = jar.is_file() and hashlib.sha256(jar.read_bytes()).hexdigest() == expected
    print('PASS' if ok else 'FAIL', match[1] if match else profile, flush=True)
    if not ok:
        failed.append(profile)
        if match:
            log = root/'.sandbox/runs'/match[1]/'client.log'
            if log.exists():
                lines = log.read_text(encoding='utf8',errors='replace').splitlines()
                print('\n'.join(x for x in lines if '[LAB] FAILED' in x or 'Caused by:' in x)[-1000:])
        print(result.stdout[-2200:], flush=True)
print(f'{len(profiles)-len(failed)}/{len(profiles)} passed; failed: {failed}')
sys.exit(int(bool(failed)))

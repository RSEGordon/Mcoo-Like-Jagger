"""Compare two completed spin_lock integrated runs, with server and client clocks separated."""
import json
import sys
from grip_report import ROOT, RUNS, INK, MUTED, plt, np, sha

OUT = ROOT / 'dist/yaw-report'
COLORS = ['#bd5329', '#00786e']


def read(name, version):
    if not name.startswith('spin_lock-') or not name[10:].isdigit():
        raise ValueError(name)
    folder = RUNS / name
    log = (folder / 'client.log').read_text(encoding='utf8', errors='replace')
    if '[LAB] complete spin_lock' not in log or '[LAB] FAILED' in log:
        raise ValueError('incomplete ' + name)
    jar, = (folder / 'mods').glob('flymetothemcoo-*.jar')
    pack, = (folder / 'config/flymetothemcoo/packs').glob('*野马65*.zip')
    if version not in jar.name:
        raise ValueError(jar)
    source = folder / 'grip.csv'
    a = np.genfromtxt(source, delimiter=',', names=True)
    if not np.array_equal(a['tick'], np.arange(-105, 231)) or not np.isfinite(a.tolist()).all():
        raise ValueError('bad trace')
    a = a[a['tick'] >= 0]
    k = np.flatnonzero(a['frame_spin'])[0]
    release = np.flatnonzero(a['forward_mps'] < -1)[0]
    if not (a['gas_key'].all() and a['right_key'].all() and (a['drive_bits'] == 12).all()
            and np.array_equal(a['hand_key'], (a['tick'] >= 5) & (a['tick'] < release))
            and not any(a[key].any() for key in ('left_key','reverse','tcs_enabled','foot_key','s_key'))
            and np.all(np.diff(a['wheel_tick']) >= 0)):
        raise ValueError('unexpected input or feedback')
    # Use the velocity and heading of the same pose, not an interpolated forward
    # speed divided by a separately sampled speed. atan2 retains the rear hemisphere.
    h = np.radians(a['yaw'])
    u = -a['vx'] * np.sin(h) + a['vz'] * np.cos(h)
    v = a['vx'] * np.cos(h) + a['vz'] * np.sin(h)
    beta = np.degrees(np.arctan2(abs(v), u))
    dt = (a['tick'] - k) / 20
    tick = a['wheel_tick'] - a['wheel_tick'][k]
    frames = np.r_[True, np.diff(tick) > 0]
    peak = k + np.argmax(beta[k:k+31])
    rate = a['yaw_rate'][tick == 8][0]
    record = dict(run=name, host=sha(jar), jagger=sha(folder / 'mods/mcoo-like-jagger.jar'),
                  pack=sha(pack), csv=sha(source), entry_tick=int(k), release_tick=int(release),
                  entry_rate=a['yaw_rate'][k], rate_400ms=rate, peak_deg=beta[peak], peak_s=dt[peak],
                  kmh=a['kmh'][peak], rear_slip=[a['rl'][peak],a['rr'][peak]])
    if version.endswith('151') and (beta[peak] < 170 or a['kmh'][peak] < 30
            or min(record['rear_slip']) < .2 or (a['yaw_rate'][k:peak+1] <= 0).any()):
        raise ValueError('did not sustain yaw into a high-speed backwards slide')
    (OUT / (version + '.csv')).write_bytes(source.read_bytes())
    return record, dt, beta, tick[frames]/20, a['yaw_rate'][frames]


def compare(old, new):
    OUT.mkdir(exist_ok=True, parents=True)
    versions = ['26.76.150','26.76.151']
    samples = [read(run, v) for run, v in zip((old,new),versions)]
    for key in ('jagger', 'pack'):
        if samples[0][0][key] != samples[1][0][key]:
            raise ValueError('changed ' + key)
    records = json.dumps([s[0] for s in samples], indent=2)
    print(records)
    (OUT / 'manifest.json').write_text(records,encoding='utf8')
    fig, axes = plt.subplots(2,1,figsize=(11.6,7.7),sharex=True)
    fig.subplots_adjust(left=.095,right=.94,top=.78,bottom=.17,hspace=.43)
    fig.text(.065,.935,'失控后保持满油、满右舵，车头还能继续转吗？',size=20,weight='bold')
    fig.text(.065,.88,'福特野马 65  /  后驱    ·    约 101 km/h 入弯    ·    右转 0.25 秒后拉手刹，倒滑超过 1 m/s 后松手刹',color=MUTED)
    axes[0].set(ylim=(0,192),yticks=[0,45,90,135,180])
    axes[1].set(ylim=(-82,152),yticks=[-60,0,60,120],xlim=(-.3,1.5))
    for ax, title, ref in zip(axes,['车头与实际滑行方向的夹角（°）','服务端横摆角速度（°/秒）    正值右转，负值左转'],[90,0]):
        ax.set_title(title,loc='left',size=12,weight='bold',pad=10)
        ax.grid(axis='y')
        ax.axvline(0,color=MUTED,ls=':',lw=1)
        ax.axhline(ref,color=MUTED,lw=1)
    for (r,t,beta,ts,rate),v,col in zip(samples,versions,COLORS):
        axes[0].plot(t,beta,lw=2.6,color=col,label='FlyMe '+v)
        axes[1].plot(ts,rate,'o-',lw=2.2,ms=4,color=col)
        for ax,x,y,offset in [(axes[0],r['peak_s'],r['peak_deg'],(9,6)),(axes[1],.4,r['rate_400ms'],(10,8 if r['rate_400ms']>0 else -11))]:
            ax.scatter(x,y,s=60,color=col,ec='white',zorder=5)
            ax.annotate(f'{y:.1f}',(x,y),xytext=offset,textcoords='offset points',color=col,weight='bold',
                        bbox=dict(facecolor='white',edgecolor='none',pad=.4))
    axes[0].legend(ncol=2,frameon=False,loc='lower right')
    axes[1].set_xlabel('首次收到失控轮帧后的时间（秒）')
    fig.text(.065,.063,'上图用同一客户端姿态的车头朝向与水平速度计算，含插值延迟。下图按服务端物理帧去重。每版各取一次完整回放。',color=MUTED,size=10)
    fig.savefig(OUT / 'yaw.png')
    plt.close(fig)


if __name__ == '__main__':
    compare(*sys.argv[1:])

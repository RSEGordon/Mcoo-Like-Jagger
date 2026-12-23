"""Verify and plot integrated-client spin replays. Pass successful spin_* run directory names."""
import argparse
import csv
import json
import zipfile
from pathlib import Path

import numpy as np
from grip_report import RUNS, ROOT, INK, MUTED, plt, PdfPages, panel, footer, first, sha, yaw

OUT = ROOT/'dist/spin-report'
ACTION = 175
LAYOUTS = ('fwd', 'drive', 'awd')
MODES = ('reference', *LAYOUTS, 'hold', 'brake', 'tcs', 'left', 'right')
LABEL = dict(zip(MODES, ['149 · 后驱旧版', '前驱', '后驱', '四驱 45:55', '松油', '脚刹', 'TCS', '左打', '右打']))
COLOR = dict(zip(MODES, ['#8796aa','#2475b3','#087c6c','#9a51b2','#2374ac','#ca4b46','#bd720c','#2475b3','#cb4f53']))
TYRES = ('fl','fr','rl','rr')

def trajectory(a):
    h = np.deg2rad(a['yaw'][ACTION])
    dx = a['x'][ACTION:] - a['x'][ACTION]
    dz = a['z'][ACTION:] - a['z'][ACTION]
    return -dx*np.cos(h)-dz*np.sin(h), dz*np.cos(h)-dx*np.sin(h)

def load(ids):
    data,manifest={},[]
    for name in ids:
        mode = name.split('-')[0].removeprefix('spin_')
        if mode not in MODES or mode in data or not name.startswith('spin_'+mode+'-') or not name.split('-',1)[1].isdigit():
            raise ValueError(name)
        folder = RUNS/name
        log = (folder/'client.log').read_text(encoding='utf8',errors='replace')
        if '[LAB] complete spin_'+mode not in log or '[LAB] FAILED' in log: raise ValueError('incomplete '+name)
        host, = (folder/'mods').glob('flymetothemcoo-*.jar')
        pack, = (folder/'config/flymetothemcoo/packs').glob('*野马65*.zip')
        with zipfile.ZipFile(host) as z: ver=json.loads(z.read('fabric.mod.json'))['version']
        expect='26.76.149' if mode=='reference' else '26.76.150'
        if ver.split('+')[0]!=expect: raise ValueError('wrong host '+name)
        if mode=='reference' and sha(host)!='ec2ebba4e254a7cbf4ee66556c60747b35c590d7ad4a550e6414767d58dc702e':
            raise ValueError('reference must be the original stationary 149 build')
        source = folder/'grip.csv'
        a = np.genfromtxt(source,delimiter=',',names=True,dtype=None,encoding='utf8')
        if not np.array_equal(a['tick'],np.arange(-105,231)) or not np.isfinite(np.array(a.tolist(),float)).all():
            raise ValueError('missing samples '+name)
        if (a['reverse'].any() or np.any(np.diff(a['wheel_tick'])<0)
                or np.any(a['drive_bits']!={'fwd':3,'awd':15}.get(mode,12))): raise ValueError('feedback '+name)
        if not np.array_equal(a['gas_key'],(a['tick']<ACTION) | (mode not in ('hold','brake'))):
            raise ValueError('throttle interrupted '+name)
        manifest.append(dict(run=name,mode=mode,version=ver,host=sha(host),jagger=sha(folder/'mods/mcoo-like-jagger.jar'),
            pack=pack.name,pack_sha256=sha(pack),csv_sha256=sha(source),frames=len(np.unique(a['wheel_tick'])),
            largest_wheel_tick_gap=int(np.diff(a['wheel_tick']).max()),rate_warnings=log.count('event=net.rate_control')))
        data[mode]=a[a['tick']>=0]
    if set(data)!=set(MODES): raise ValueError(set(MODES)^set(data))
    if len({m['jagger'] for m in manifest})!=1 or len({m['host'] for m in manifest if m['mode']!='reference'})!=1:
        raise ValueError('mixed builds')
    if len({m['pack_sha256'] for m in manifest if m['mode'] not in ('awd','fwd')})!=1: raise ValueError('mixed RWD packs')
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/'manifest.json').write_text(json.dumps(manifest,indent=2,ensure_ascii=False),encoding='utf8')
    for m in manifest: (OUT/(m['mode']+'.csv')).write_bytes((RUNS/m['run']/'grip.csv').read_bytes())
    return data

def metrics(d):
    rows={}
    for k in MODES:
        a=d[k]; v=a['forward_mps']; i=first(a,v < -1)
        if i is None or not a['spin'].any(): raise ValueError(k)
        cross=first(a,(a['tick']>i)&(v>=0))
        if k=='reference':
            if a['kmh'][-1]>.72 or a['rl'][-1]<.5: raise ValueError('reference did not reproduce stationary spin')
            cross=None
        elif cross is None or cross>=ACTION: raise ValueError('missing crossing '+k)
        projection=0
        if cross is not None:
            sl=slice(cross,ACTION+1);h=np.radians(a['yaw'][sl][1:])
            projection=np.sum(np.diff(a['z'][sl])*np.cos(h)-np.diff(a['x'][sl])*np.sin(h))
        recovery=first(a,(a['tick']>ACTION)&(a['spin']==0))
        x,z=trajectory(a)
        if k in LAYOUTS and (a['spin'][cross:]==0).any(): raise ValueError('interrupted wheelspin '+k)
        if k in LAYOUTS and (projection<2 or v[-1]<2): raise ValueError('insufficient forward displacement '+k)
        if k in ('hold','tcs') and (recovery is None or v[recovery]<.5): raise ValueError('recovery while rolling '+k)
        if k in ('left','right') and (x[-1]*(1 if k=='right' else -1)<.2): raise ValueError('wrong steering '+k)
        rows[k]=dict(mode=k,reverse_slide_tick=i,min_signed_mps=min(v),cross_tick=cross,
            forward_distance_after_cross=projection,v_175=v[ACTION],v_end=v[-1],
            **{tyre:a[tyre][ACTION] for tyre in TYRES},recovery_tick=recovery,
            recovery_mps=v[recovery] if recovery else None,tcs_ticks=a['tcs'].sum(),
            delta_yaw=yaw(a)[-1]-yaw(a)[ACTION],right=x[-1],ahead=z[-1])
    with (OUT/'metrics.csv').open('w',encoding='utf-8-sig',newline='') as f:
        w=csv.DictWriter(f,fieldnames=list(rows['drive'])); w.writeheader();w.writerows(rows.values())
    return rows

def sheet(number,title,subtitle):
    fig=plt.figure(figsize=(14,9),facecolor='#f6f9fa')
    fig.text(.06,.943,'JAGGER 3.1.5     /     FLYME 26.76.150     •     MC 26.2     /     失控后操控实测',color=COLOR['drive'],weight='bold')
    fig.text(.94,.943,f'{number}  /  2',ha='right',color=MUTED)
    fig.text(.06,.879,title,size=23,weight='bold');fig.text(.06,.83,subtitle,size=12,color=MUTED)
    return fig

def motion(d,rows,pdf):
    fig=sheet(1,'持续给油，倒滑后能否重新前进？','W 全程按住，关闭 TCS、ESC 和自动反打。0 秒右转，0.25 秒拉手刹，沿车头速度低于 −1 m/s 后松手刹并回正。')
    ax=panel(fig,[.09,.495,.84,.255],'沿车头方向速度（m/s）   /   负值为倒滑，正值为前进')
    ax.axhline(0,color=INK,lw=1)
    for k in ('reference',*LAYOUTS):
        a=d[k];ax.plot(a['tick']/20,a['forward_mps'],lw=2.6,color=COLOR[k],ls='--' if k=='reference' else '-',label=LABEL[k])
        if k!='reference':ax.scatter(rows[k]['cross_tick']/20,0,s=45,c=COLOR[k],edgecolors='white',zorder=7)
    ax.set_xlim(0,11.5);ax.set_xlabel('右转后时间（秒）');ax.legend(loc='upper right',ncol=4,frameon=False,fontsize=10)
    for j,k in enumerate(LAYOUTS):
        r=rows[k];a=d[k];x=.086+j*.3
        ax=panel(fig,[x,.205,.249,.163],LABEL[k]+'   /   四轮滑移率（%）')
        for tyre,c,l in zip(TYRES,['#267aca','#79b3dd','#d87128','#933b14'],['左前','右前','左后','右后']):
            ax.step(a['tick']/20,a[tyre]*100,where='post',label=l,color=c,lw=2,ls='--' if tyre[1]=='r' else '-')
        ax.set(xlim=(2,11.5),ylim=(-110,110),yticks=[-100,0,100],xticks=[2,4,6,8,10]);ax.axhline(0,color=MUTED,lw=.6)
        ax.legend(loc='lower right',fontsize=8,ncol=2,frameon=False)
        fig.text(x,.149,f"{r['cross_tick']/20:.2f} 秒过零   ·   末速 {r['v_end']:.2f} m/s",color=COLOR[k],weight='bold')
        fig.text(x,.113,f"过零至 8.75 秒，沿车头累计 {r['forward_distance_after_cross']:.1f} 格",size=10,color=MUTED)
    footer(fig,'蓝色为前轮，橙色为后轮。滑移率来自服务端轮胎模型；同轴两轮读数接近时曲线重叠。',
           '灰色混凝土 · 官方野马 65 后驱，前驱与四驱为隔离测试副本。每组一次，按客户端 20 tick/s 对齐，轮帧约 10 Hz。')
    fig.savefig(OUT/'01-power.png');pdf.savefig(fig);plt.close(fig)

def controls(d,rows,pdf):
    fig=sheet(2,'车轮仍在空转时，方向和踏板能否起作用？','后驱野马 65  ·  右转后 8.75 秒切换操作，以下各图从此刻开始计时。左打和右打各保持 1.25 秒后回正。')
    ax=panel(fig,[.09,.222,.354,.5],'车身中心轨迹   /   单位：格')
    for k in ['left','drive','right']:
        x,z=trajectory(d[k]);c=COLOR[k];ax.plot(x,z,c=c,lw=2.6,label=LABEL[k] if k!='drive' else '回正');ax.scatter(x[-1],z[-1],color=c,s=38)
    ax.set_aspect('equal',adjustable='datalim');ax.set_xlabel('横移（左负右正）');ax.set_ylabel('沿操作起点车头方向');ax.legend(frameon=False,ncol=3,loc='lower center',bbox_to_anchor=(.5,-.27))
    for j,title in enumerate(['水平车速（km/h）','后轮平均滑移率（%）']):
        ax=panel(fig,[.55,.515-.333*j,.385,.21],title)
        for k in ['drive','hold','brake','tcs']:
            a=d[k][ACTION:];val=a['kmh'] if j==0 else 50*(a['rl']+a['rr'])
            ax.plot((a['tick']-ACTION)/20,val,c=COLOR[k],lw=2.4,label=LABEL[k] if k!='drive' else '持续给油',drawstyle='steps-post' if j else 'default')
        ax.set_xlim(0,2.75);ax.set_xlabel('操作后时间（秒）')
        if j==0:ax.legend(ncol=4,loc='upper center',bbox_to_anchor=(.5,1.52),fontsize=9,frameon=False)
    footer(fig,'松油组与脚刹组均释放 W；TCS 组保持 W 并启用牵引力控制。方向对照全程给油。',
           '单人集成服、合成键鼠。轨迹以操作时车头为基准重新对齐，朝向变化与车身位移分别计算。')
    fig.savefig(OUT/'02-controls.png');pdf.savefig(fig);plt.close(fig)

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('ids',nargs='*');args=parser.parse_args()
    ids=args.ids or [r['run'] for r in json.loads((OUT/'manifest.json').read_text(encoding='utf8'))]
    data=load(ids);rows=metrics(data)
    with PdfPages(OUT/'spin.pdf') as pdf: motion(data,rows,pdf);controls(data,rows,pdf)
    with zipfile.ZipFile(OUT/'telemetry.zip','w',zipfile.ZIP_DEFLATED) as z:
        for name in ['manifest.json','metrics.csv',*(k+'.csv' for k in MODES)]: z.write(OUT/name,name)
    print(OUT)

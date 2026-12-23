"""Run the isolated Minecraft grip comparison or redraw it from an explicit set of run IDs."""
import argparse
import csv
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import zipfile

import matplotlib as mpl
mpl.use('Agg')
import matplotlib.pyplot as plt
from matplotlib.backends.backend_pdf import PdfPages
from matplotlib.ticker import MultipleLocator
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
RUNS = ROOT/'.sandbox/runs'
OUT = ROOT/'dist/grip-report'
OLD, NEW = '26.76.147', '26.76.149'
MODES = {'power':'持续给油', 'lift':'松油', 'foot':'脚刹 + ABS', 's':'S 键 + ABS',
         'noabs':'脚刹关 ABS', 'hold':'失控后松油', 'tcs':'失控后启用 TCS'}
COL = dict(zip(MODES, ['#7254be','#187fa0','#008363','#d8800f','#d34b4b','#097d76','#9652b6']))
INK, MUTED, OLD_COLOR, PALE = '#112f45','#496074','#8796aa','#e1ebee'
mpl.rcParams.update({'font.family':'Microsoft YaHei','font.size':11,'axes.spines.top':False,
    'axes.spines.right':False,'axes.spines.left':False,'axes.edgecolor':PALE,'axes.unicode_minus':False,
    'text.color':INK,'axes.labelcolor':MUTED,'axes.titlecolor':INK,'xtick.color':MUTED,
    'ytick.color':MUTED,'xtick.major.size':0,'ytick.major.size':0,'axes.axisbelow':True,
    'grid.color':PALE,'grid.linewidth':.8,'pdf.fonttype':42,'savefig.dpi':165})

def sha(p):
    return hashlib.sha256(p.read_bytes()).hexdigest()

def run_suite(jar):
    ids=[]
    for version in [NEW, OLD]:
        env=dict(os.environ, LAB_DRIFT_SPIN='true', LAB_SPIN_PR=str(jar.resolve()) if version==NEW else '')
        names=['grip_'+m for m in MODES if m!='tcs' or version==NEW]
        proc=subprocess.run([sys.executable,'-X','utf8','tools/probe/regression.py',*names],
                            cwd=ROOT,env=env,stdout=subprocess.PIPE,encoding='utf8',errors='replace')
        print(proc.stdout,flush=True)
        proc.check_returncode()
        ids.extend(re.findall(r'^PASS (grip_\w+-\d+)',proc.stdout,re.M))
    return ids

def collect(ids):
    data={}
    manifest=[]
    for name in ids:
        m=re.fullmatch(r'grip_([a-z]+)-\d+',name)
        if not m or m[1] not in MODES: raise ValueError(name)
        folder=RUNS/name
        mode=m[1]
        host,=(folder/'mods').glob('flymetothemcoo-*.jar')
        pack,=(folder/'config/flymetothemcoo/packs').glob('*野马65*.zip')
        with zipfile.ZipFile(host) as z: version=json.loads(z.read('fabric.mod.json'))['version'].split('+')[0]
        client_log=(folder/'client.log').read_text(encoding='utf8',errors='replace')
        if '[LAB] complete grip_'+mode not in client_log or '[LAB] FAILED' in client_log:
            raise ValueError('incomplete: '+name)
        if not json.loads((folder/'config/flymetothemcoo/server.json').read_text(encoding='utf8'))['driftSpin']:
            raise ValueError('spin disabled: '+name)
        source=folder/'grip.csv'
        a=np.genfromtxt(source,delimiter=',',names=True,dtype=None,encoding='utf8')
        end=230 if mode in ('hold','tcs') else 30
        if not np.array_equal(a['tick'],np.arange(-105,end+1)) or not np.isfinite(np.array(a.tolist(),float)).all():
            raise ValueError('missing samples: '+name)
        if not np.all(np.diff(a['wheel_tick'])>=0) or np.any(a['reverse']): raise ValueError(name)
        for tyre in ('fl','fr','rl','rr'):
            if np.any(np.abs(a[tyre])>1): raise ValueError('invalid slip: '+name)
        if (version,mode) in data: raise ValueError('duplicate: '+name)
        data[version,mode]=a[a['tick']>=0]
        manifest.append(dict(run=name,version=version,mode=mode,flyme=sha(host),jagger=sha(folder/'mods/mcoo-like-jagger.jar'),
            pack=pack.name,pack_sha256=sha(pack),samples=len(a),wheel_frames=len(np.unique(a['wheel_tick'])),
            largest_wheel_tick_gap=int(np.diff(a['wheel_tick']).max()),rate_warnings=client_log.count('event=net.rate_control'),
            incomplete_contact_ticks=int((a['contact_bits']!=15).sum()),csv_sha256=sha(source)))
    required={(v,k) for v in [NEW,OLD] for k in MODES if k!='tcs' or v==NEW}
    if set(data)!=required: raise ValueError('missing or unexpected groups: '+str(set(data)^required))
    for key in ('jagger','pack_sha256'):
        if len({r[key] for r in manifest})!=1: raise ValueError('mixed '+key)
    for v in [NEW,OLD]:
        if len({r['flyme'] for r in manifest if r['version']==v})!=1: raise ValueError('mixed host')
    for k in ('power','lift','foot','s','noabs'):
        for key in ('gas_key','s_key','foot_key','right_key','hand_key','tcs_enabled'):
            if not np.array_equal(data[OLD,k][key],data[NEW,k][key]): raise ValueError('input mismatch: '+k)
    OUT.mkdir(parents=True,exist_ok=True)
    (OUT/'manifest.json').write_text(json.dumps(manifest,ensure_ascii=False,indent=2),encoding='utf8')
    for r in manifest:
        (OUT/(r['version']+'-'+r['mode']+'.csv')).write_bytes((RUNS/r['run']/'grip.csv').read_bytes())
    return data

def yaw(a):
    return np.rad2deg(np.unwrap(np.deg2rad(a['yaw']-a['yaw'][0])))

def path(a):
    rad=np.deg2rad(a['yaw'][0]); x=a['x']-a['x'][0]; z=a['z']-a['z'][0]
    return -x*np.cos(rad)-z*np.sin(rad),z*np.cos(rad)-x*np.sin(rad)

def first(a,mask):
    ticks=a['tick'][mask]
    return int(ticks[0]) if len(ticks) else None

def rear(a): return (a['rl']+a['rr'])/2
def front(a): return (a['fl']+a['fr'])/2
def lock(a): return (a['lock_bits']&3)!=0

def metrics(data):
    rows=[]
    for (v,k),a in sorted(data.items()):
        x,z=path(a); h=yaw(a)
        row={'version':v,'mode':k,'entry_kmh':a['kmh'][0]}
        if k in ('tcs','hold'):
            stop=(a['kmh']<.72)&(a['tick']<155)
            row.update(first_spin_tick=first(a,a['spin']==1),first_backward_tick=first(a,a['forward_mps']<-1),
                       first_stop_tick=first(a,stop),stationary_rear_spin_ticks=int((stop&(rear(a)>.5)).sum()),
                       kmh_tick154=a['kmh'][154],rear_tick154=rear(a)[154],front_tick154=front(a)[154],
                       hand_release_tick=first(a,(a['tick']>5)&(a['hand_key']==0)),
                       spin_exit_tick=first(a,(a['tick']>np.argmax(a['spin']))&(a['spin']==0)),
                       tcs_ticks=int(a['tcs'].sum()),final_kmh=a['kmh'][-1])
        else:
            for t in (16,30):
                row.update({f'yaw_{t}':h[t],f'kmh_{t}':a['kmh'][t],f'right_{t}':x[t],f'ahead_{t}':z[t],
                            f'path_m_{t}':np.hypot(np.diff(x[:t+1]),np.diff(z[:t+1])).sum(),
                            f'front_lock_ticks_{t}':int(lock(a)[1:t+1].sum()),f'abs_ticks_{t}':int(a['abs'][1:t+1].sum())})
            row['first_front_lock_tick']=first(a,lock(a))
        rows.append(row)
    with (OUT/'metrics.csv').open('w',newline='',encoding='utf-8-sig') as f:
        w=csv.DictWriter(f,fieldnames=list(dict.fromkeys(c for row in rows for c in row)))
        w.writeheader();w.writerows(rows)

def interactive(data):
    series={}
    for (v,k),a in data.items():
        fields=['kmh','forward_mps','yaw','slip_deg','fl','fr','rl','rr','contact_bits','lock_bits',
                'spin','abs','tcs','gas_key','foot_key','s_key','right_key','hand_key','wheel_tick']
        series[v+'-'+k]=np.column_stack([yaw(a) if f=='yaw' else a[f] for f in fields]).round(6).tolist()
    template=Path(__file__).with_name('grip_view.html').read_text(encoding='utf8')
    (OUT/'index.html').write_text(template.replace('__GRIP_DATA__',json.dumps(series,separators=(',',':'))),encoding='utf8')

def page(n,title,subtitle):
    fig=plt.figure(figsize=(14,9),facecolor='#f6f9fa')
    fig.text(.055,.945,f'JAGGER    /    3.1.5     +     FLYME     •     MC 26.2    /    地面驾驶实测                                      FORD MUSTANG 65     /     RWD',color='#087c73',weight='bold',size=11)
    fig.text(.944,.945,f'{n:02d}   /   03',ha='right',color=MUTED,weight='bold')
    fig.text(.055,.88,title,weight='bold',size=23)
    fig.text(.055,.832,subtitle,color=MUTED,size=12)
    return fig

def panel(fig,rect,title):
    ax=fig.add_axes(rect,facecolor='white');ax.grid(True)
    ax.set_title(title,loc='left',pad=11,weight='bold',fontsize=12)
    ax.tick_params(pad=7)
    return ax

def footer(fig,one,two):
    fig.text(.055,.066,one,size=10.5,weight='bold')
    fig.text(.055,.031,two,color=MUTED,size=9.7)

def save(fig,pdf,name):
    fig.savefig(OUT/(name+'.png'));pdf.savefig(fig);plt.close(fig)

def turning(data,pdf):
    modes=['power','lift','foot','s','noabs']
    fig=page(1,'同速入弯   /   松油与制动时，车头转过多少？',
             '灰色混凝土  ·  约 100.8 km/h 直线入弯  ·  同时按住右转键并切换踏板  ·  以按键后 0.8 秒为比较点')
    ax=panel(fig,[.17,.473,.745,.29],'车头偏转角（°）    /    同一 Jagger 客户端，切换 FlyMe 版本')
    for v,off,c in [(OLD,.17,OLD_COLOR),(NEW,-.17,COL['hold'])]:
        y=np.arange(5)[::-1]+off; vals=[yaw(data[v,k])[16] for k in modes]
        ax.barh(y,vals,.29,color=c,label=v+('  官方版' if v==OLD else '  测试版'))
        for yi,val in zip(y,vals):ax.text(val+.5,yi,f'{val:.1f}°',va='center',color=c,weight='bold',size=10)
    ax.set_yticks(np.arange(5)[::-1],labels=[MODES[k] for k in modes]);ax.grid(False,axis='y');ax.set_xlim(0,max(45,ax.get_xlim()[1]+4));ax.legend(loc='upper right',bbox_to_anchor=(1.03,1.19),frameon=False,ncol=2,fontsize=10)
    for j,(title,fn) in enumerate([('测试版  /  车头偏转角（°）',yaw),('测试版  /  水平车速（km/h）',lambda a:a['kmh'])]):
        ax=panel(fig,[.09+j*.462,.165,.39,.17],title)
        for k in modes:
            a=data[NEW,k];ax.plot(a['tick']/20,fn(a),color=COL[k],lw=2.4,ls='--' if k=='s' else '-',label=MODES[k])
        ax.axvline(.8,color=INK,ls=':',lw=1.2);ax.set_xlim(0,1.5);ax.set_xlabel('入弯时间（秒）');ax.xaxis.set_major_locator(MultipleLocator(.25))
    fig.legend(*ax.get_legend_handles_labels(),ncol=5,loc='center',bbox_to_anchor=(.50,.405),frameon=False,fontsize=10)
    footer(fig,'车头偏转包含甩尾产生的偏航。比较实际路线，请看第 2 页的车辆中心轨迹。',
           '每种工况每版 1 次，客户端 20 tick/s。ESC、TCS、自动反打关闭。灰色与绿色条对比 16 tick，折线覆盖 30 tick。')
    save(fig,pdf,'01-turn')

def paths(data,pdf):
    fig=page(2,'行驶轨迹   /   相同的右转输入，车身实际走向哪里？',
             '各车入弯位置和初始航向对齐  ·  向上为入弯前方，向右为弯内  ·  横纵等比例  ·  每条线为 1.5 秒')
    modes=['power','lift','foot','s','noabs']
    allxy=[path(data[v,k]) for v in (OLD,NEW) for k in modes]
    xmax=max(max(x) for x,z in allxy);zmax=max(max(z) for x,z in allxy)
    for j,v in enumerate((OLD,NEW)):
        ax=panel(fig,[.07+j*.35,.181,.29,.54],v+('   官方版' if not j else '   测试版'))
        for k in modes:
            x,z=path(data[v,k]);ax.plot(x,z,lw=2.5,color=COL[k],ls='--' if k=='s' else '-',label=MODES[k]);ax.scatter(x[16],z[16],c=COL[k],s=35,zorder=5,ec='white',lw=.7);ax.scatter(x[-1],z[-1],c=COL[k],s=30,marker='s',zorder=5)
        ax.set(xlim=(-1,xmax+2),ylim=(-1,zmax+2),xlabel='向右（格）',ylabel='向前（格）');ax.set_aspect('equal');ax.xaxis.set_major_locator(MultipleLocator(5))
    fig.legend(*ax.get_legend_handles_labels(),loc='center',bbox_to_anchor=(.455,.785),ncol=5,frameon=False)
    ax=panel(fig,[.742,.485,.21,.222],'测试版  /  前轮抱死')
    for i,k in enumerate(['foot','s','noabs']):
        a=data[NEW,k];ax.step(a['tick']/20,lock(a)*.68+2-i,where='post',color=COL[k],lw=2.4)
    ax.set_yticks([2,1,0],['脚刹','S 键','关 ABS']); ax.set_ylim(-.2,2.9);ax.set_xlim(0,1.5);ax.set_xlabel('入弯时间（秒）');ax.xaxis.set_major_locator(MultipleLocator(.5))
    fig.text(.738,.37,'测试版  /  前轮抱死采样',size=12,weight='bold')
    for j,k in enumerate(['foot','s','noabs']):
        a=data[NEW,k];fig.text(.74,.321-j*.055,MODES[k],color=COL[k],weight='bold');fig.text(.945,.321-j*.055,f'{lock(a)[1:].sum()} / 30 tick',ha='right')
    footer(fig,'圆点：0.8 秒位置。方块：1.5 秒位置。制动缩短行驶距离，不能只用终点横移量比较转向。',
           '右图台阶升高表示至少一只前轮报告抱死。四轮数据约 10 Hz，按客户端 tick 保留最近样本，计数不等于独立包数。')
    save(fig,pdf,'02-paths')

def spins(data,pdf):
    a=data[NEW,'hold'];b=data[NEW,'tcs'];o=data[OLD,'hold']
    fig=page(3,'失控滑停   /   车身停了，后轮还在转吗？',
             '右转后 0.25 秒拉手刹  ·  车头方向速度低于 −1 m/s 时松手刹并回正，保持油门  ·  7.75 秒开始恢复操作')
    axes=[panel(fig,[.095,y,.835,.15],title) for y,title in zip([.6,.38,.16],['水平车速（km/h）','后轮平均滑移率（%）    /    正值为空转，负值为制动滑移','测试版  /  失控标记与 TCS 介入'])]
    groups=[(o,OLD_COLOR,'147  官方版 · 松油组'),(a,COL['hold'],'149  测试版 · 松油组'),(b,COL['tcs'],'149  测试版 · TCS 组')]
    for d,c,label in groups:
        for ax,vals in zip(axes,[d['kmh'],100*rear(d)]):
            ax.plot(d['tick']/20,vals,lw=2.3,color=c,label=label,ls='--' if d is b else '-',drawstyle='steps-post' if ax==axes[1] else 'default')
    axes[1].plot(a['tick']/20,front(a)*100,color='#c5791e',lw=1.6,ls=':',drawstyle='steps-post',label='149  松油组 · 前轮')
    axes[1].set_yticks([-100,0,100]);axes[1].set_ylim(-120,120)
    axes[1].legend(ncol=4,loc='center',bbox_to_anchor=(.54,2.72),frameon=False,fontsize=10)
    for i,(d,key,c) in enumerate([(a,'spin',COL['hold']),(b,'spin',COL['tcs']),(b,'tcs','#d8800f')]):
        axes[2].fill_between(d['tick']/20,2-i,2-i+.58*d[key],step='post',color=c)
    axes[2].set_yticks([2.3,1.3,.3],['松油组失控','TCS 组失控','TCS 介入'],fontsize=9);axes[2].set_ylim(-.15,2.85)
    stop=first(a,a['kmh']<.72)
    for ax in axes:
        ax.set_xlim(0,11.5);ax.xaxis.set_major_locator(MultipleLocator(1));ax.axvline(7.75,color=INK,ls=':',lw=1.4);ax.axvline(9.5,color=COL['hold'],ls=':',lw=1.4)
        if stop is not None and stop<155:ax.axvspan(stop/20,7.75,color='#58c7ae',alpha=.13)
    axes[0].text(7.65,87,'松油 / 开 TCS',ha='right',size=10);axes[0].text(9.6,52,'松油组再给油',size=10,color=COL['hold'],bbox=dict(facecolor='white',alpha=.87,edgecolor='none',pad=2));axes[2].set_xlabel('距开始右转（秒）')
    footer(fig,f'7.70 秒，测试版松油组：车速 {a["kmh"][154]:.1f} km/h，前轮 {front(a)[154]*100:.0f}%，后轮 {rear(a)[154]*100:.0f}%。浅绿区从车速低于 0.72 km/h 开始。',
           '松油组在 7.75–9.50 秒释放 W；TCS 组始终按住 W，在 7.75 秒开启 TCS。滑移率为 FlyMe 服务端轮胎模型估算。')
    save(fig,pdf,'03-spin')

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    source=p.add_mutually_exclusive_group(required=True)
    source.add_argument('--run',type=Path,help='26.76.149 standalone JAR; build client and compile probes first')
    source.add_argument('--ids',nargs='+',help='13 successful run directory names')
    source.add_argument('--manifest',type=Path,help='redraw using the original sandbox runs')
    args=p.parse_args()
    ids=args.ids or (run_suite(args.run) if args.run else [r['run'] for r in json.loads(args.manifest.read_text(encoding='utf8'))])
    data=collect(ids);metrics(data);interactive(data)
    with PdfPages(OUT/'Jagger-grip.pdf') as pdf:
        turning(data,pdf);paths(data,pdf);spins(data,pdf)
    with zipfile.ZipFile(OUT/'telemetry.zip','w',zipfile.ZIP_DEFLATED) as z:
        for f in [OUT/'metrics.csv',OUT/'manifest.json',*sorted(OUT.glob('26.76.*-*.csv'))]: z.write(f,f.name)
    print(OUT)

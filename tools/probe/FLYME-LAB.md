# Jagger 客户端实验

## 飞船和固定翼倒飞贴地

方块碰撞与触地由 FlyMe 服务端裁决。[FlyMe 的倒飞碰撞修复](https://github.com/McooServers/FlyMetotheMcoo/commit/04ec289b14ea7752b909f8a695e525a8dff30399) 基于 `26.91.168+26.2`。Jagger 3.2.2 从载具局部半高计算镜头中心，避免对已转动的碰撞箱重复施加横滚。只更新 Jagger 仍可复现穿地。

按下节准备沙箱并构建 Jagger 和探针。使用单独的 PowerShell 会话，指定 HiOre 26.101.119、Fabric API 0.161.2 和两款载具包所在目录。探针从中只读复制 `t65_starship_v1.1.2.zip` 与 `skylark_s1_v5.0.8.zip`，每个新存档只加载对应的一个实测包。这两个版本的机身尺寸和模型顶点是探针的独立参照。

```powershell
$env:LAB_HIORE = (Get-Item -LiteralPath '<HiOre 26.101.119 JAR>').FullName
$env:LAB_FABRIC_API_JAR = (Get-Item -LiteralPath '<Fabric API JAR>').FullName
$env:LAB_AIR_PACKS = (Get-Item -LiteralPath '<载具包目录>').FullName
$env:LAB_FLY = (Get-Item -LiteralPath '<FlyMe 26.91.168 原版 JAR>').FullName
$env:LAB_INVERTED_BASELINE = '1'
python -X utf8 tools/probe/run.py inverted_ship inverted_plane
Remove-Item Env:LAB_INVERTED_BASELINE
$env:LAB_FLY = (Get-Item -LiteralPath '<FlyMe 修复版 JAR>').FullName
python -X utf8 tools/probe/run.py inverted_ship inverted_plane camera_roll
```

探针在超平坦世界定位玩家并召唤载具，随后只通过 Jagger 按键起飞、翻滚和下降。飞船翻转后继续按机身升力键压向地面，固定翼在离地 10 格后滚转，再轻拉机头进入倒飞下沉。负例要求复现机身埋入两格以上且代理箱仍直立。修复版检查两端的代理箱均转到机体原点下方，并在集成服核对首次触地。飞船压地 12 刻后反向加力，固定翼保持油门。两者都要在首次接触至少 20 刻后处于飞行状态，且箱底高于地面 1 格以上。

每个实例的 `client.log` 中，`gap` 是旋转后定义箱最低角相对地面 Y = −60 的高度，`topGap` 使用飞船舱盖边框或云雀尾灯顶部顶点与服务端实际姿态独立计算。负值表示进入地面，倒飞触地容差为 0.02 格。该检查覆盖两个指定的静态参考点，未逐顶点检验动画中的机翼。

## 3.1.12 · HiOre 2.0 与 FlyMe 26.80.155

按 [README](../../README.md#开发与测试) 准备依赖、测试资源和 Vue 编译器，先用 JDK 25 构建。以下命令在项目根目录执行，路径按本地依赖目录调整。只读入指定的 JAR 和样例包。每个场景在 `.sandbox/runs` 中独立启动一个隐藏的 26.2 客户端，不接入日常存档。请串行运行，避免多个集成服争用 CPU 造成遥测过期。

运行前另备 `.sandbox/deps/fabric-api-0.161.0+26.2.jar`，也可以用 `LAB_FABRIC_API_JAR` 指向兼容的新版，例如 0.161.2。手柄实验还需要在 `.sandbox/fa` 放好 YACL 和 MixinExtras 0.5.5。FlyMe 客户端与样例合集取自 [26.80.155 发布页](https://github.com/McooServers/FlyMetotheMcoo/releases/tag/v26.80.155%2B26.2)。

```powershell
$env:GRADLE_USER_HOME = (Resolve-Path '.sandbox/gradle').Path
.\gradlew.bat --offline --max-workers 2 build
.\tools\probe\compile.ps1
$env:LAB_HIORE = (Resolve-Path '.sandbox/deps/hiore2.0-26.70.98+26.2.jar').Path
$env:LAB_FLY = (Resolve-Path '.sandbox/hiore2/mods/flymetothemcoo-26.80.155+26.2.jar').Path
$env:LAB_PACKS = (Resolve-Path '.sandbox/hiore2/public-example-packs.zip').Path
$env:LAB_PUBLIC_DROPLET = '1'
$env:LAB_TIMING = '1'
$env:LAB_SIZE = '1280x720'
python -X utf8 tools/probe/run.py hub ui ship_ui workshop workshop_awd
python -X utf8 tools/probe/run.py ship_coast ship_gap ship_gap_hold ship_gap_cancel ship_gap_timeout ship_gap_menu
python -X utf8 tools/probe/run.py plane_cruise plane_feel body_loop heli_rescue starship
python -X utf8 tools/probe/run.py droplet_pad plane_pad road_pad wheel_assists spin_tcs
```

- `hub` 从标题页和游戏内 H 进入。检查三种主题的 SVG、透明图层、完整两行简介、搜索、收藏、页面点击和退出后的字体恢复。设置 `LAB_CLAIR` 后还会载入指定的 Clair de Mcoo，检查图标不会串到其他卡片。用 `LAB_LANG=en_us`、`LAB_SIZE=854x480` 复测小窗口。截图在各次运行的 `screenshots` 中，名称顺序见日志里的 `[LAB] screenshot`。
- `ship_coast` 使用真实遥测。确认就座后才开始计时，巡航速度超过 44 m/s 后再掉头，期间任何非预期的空姿态都会中止测试。另将 `LAB_FLY` 指向 26.76.152 跑 `ship_fallback`，验证旧版仍可正常驾驶。
- 只有 `ship_gap*` 用探针在本地模拟遥测过期，同时隐藏姿态和操控能力。单独检查松键后断两刻、按住时断两刻、期间制动、断九刻、期间开菜单。检查空窗期立即放权、恢复后重新取样，以及取消时不恢复油门。这个注入只打包进 `aero_lab.jar`。
- `plane_cruise` 保留普通机翼，测跑道起飞、俯仰边界和侧倾回正。新版气动模型下 `plane_feel` 和 `body_loop` 使用 FlyMe 的 AEROBATIC 模板，后者的测试机将引擎速度设为 0.07 以保持回环顶部的空速。更改仅写入当次存档的测试包。
- `LAB_PACKS` 指向包含水滴和野马 65 子压缩包的 FlyMe 官方样例合集。手柄场景使用隔离的 Controlify 模拟输入。`LAB_DISTANCE` 和 `LAB_SIMULATION_DISTANCE` 默认分别为 4 和 5。26.2 新实例可能按画质预设重新设置距离，探针会切到自定义画质并在进入世界后校验实际值。设置 16 和 12 可复测原来的高视距场景。开启 `LAB_TIMING` 后，`client.log` 记录遥测年龄和两侧 tick 差，`timing.log` 记录 JVM 暂停。

验收时核对启动依赖、`GLFW_VISIBLE=0`、`[LAB] world loaded, virtual focus=true`、目标场景的 `[LAB] complete`、无 `[LAB] FAILED` 和退出码 0。旧版实验可在新的 PowerShell 会话中运行，避免 `LAB_FLY` 覆盖历史场景的版本选择。

## 26.76.151 满舵失控与横摆惯性

先按下文准备沙箱。用同一 Jagger 客户端和官方野马 65，分别在 150 和 151 的独立实例中跑 `spin_lock`。持续按 W 和右方向，右转后第 5 tick 拉手刹，车头方向速度低于 −1 m/s 时只松手刹。对照组 `spin_power` 不拉手刹，观察原厂车在干地持续给油转弯。原 `spin_drive` 仍然松手刹并回正。为容纳更长的惯性滑行，混凝土测试区向负 X 方向扩展 96 格。

```powershell
.\tools\probe\compile.ps1
$env:LAB_SPIN_PR = (Resolve-Path '<150 standalone JAR>').Path
python -X utf8 tools/probe/regression.py spin_lock
$env:LAB_SPIN_PR = (Resolve-Path '<151 standalone JAR>').Path
python -X utf8 tools/probe/regression.py spin_lock spin_drive spin_tcs spin_hold spin_brake spin_power spin
python -X utf8 tools/probe/yaw_report.py <150 的 spin_lock 实例名> <151 的 spin_lock 实例名>
Remove-Item Env:LAB_SPIN_PR
```

`dist/yaw-report` 保存原始 CSV、版本哈希和对照图。以 `frame_spin` 第一次变为 1 为时间零点，`yaw_rate` 是同一轮帧的横摆角速度，右正左负，按 `wheel_tick` 去重。`vx`、`vz` 是客户端水平速度分量（m/s）。完整夹角取同一姿态的车头向量与速度向量之间的 0–180° 夹角，保留倒滑信息。`slip_deg` 仍为 API 原值。轮帧与姿态存在插值时差。

## 26.76.150 失控后牵引力与操控

使用同一套 Jagger 构建、官方示例包和下述沙箱依赖。`spin_reference` 使用最初的 26.76.149 测试包（SHA-256 以 `ec2ebba4` 开头）。`spin_drive` 使用官方后驱野马；`spin_fwd` 和 `spin_awd` 只在一次性沙箱内生成前驱和四驱（前 45%）副本。其余场景使用后驱。每场从约 100.8 km/h 开始右转，5 tick 后拉手刹，倒滑超过 1 m/s 后松手刹并回正。持续给油组到结束不松 W；其他组第 175 tick 起分别松油、开 TCS、踩脚刹或左右打方向。只统计倒滑过零之后沿每拍车头方向投影的位移，避免把失控前期的惯性滑行计为重新起步。

```powershell
$env:LAB_SPIN_PR = (Resolve-Path '<FlyMe 26.76.150 standalone JAR>').Path
python -X utf8 tools/probe/regression.py spin_drive spin_fwd spin_awd spin_hold spin_tcs spin_left spin_right spin_brake
$env:LAB_SPIN_PR = (Resolve-Path '<FlyMe 26.76.149 standalone JAR>').Path
python -X utf8 tools/probe/regression.py spin_reference
Remove-Item Env:LAB_SPIN_PR
python -X utf8 tools/probe/spin_report.py <上述九个 PASS 实例名，以空格分隔>
```

报告写入 `dist/spin-report`。`drive_bits` 用低四位记录前左、前右、后左、后右驱动状态，`left_key` 为左转按键。报告校验 JAR、载具包、场景完整性及油门输入。已有报告可保留原始实例后执行 `python -X utf8 tools/probe/spin_report.py` 重画。

## 实机抓地对照图

准备好下方游戏沙箱后，使用 JDK 25、Python 3、NumPy、Matplotlib 和微软雅黑。保留 `.sandbox/deps` 下的官方 FlyMe 26.76.147、HiOre 26.56.79 和 `public-example-packs.zip`，再指定测试版 JAR。每次均使用同一 Jagger 构建和官方野马；在隔离客户端启动单人集成服，通过合成按键驾驶。脚本不操作桌面键鼠。

```powershell
.\gradlew.bat --offline build
.\tools\probe\compile.ps1
python -X utf8 tools/probe/grip_report.py --run '<FlyMe 26.76.149 standalone JAR>'
# 保留原始沙箱目录时，可只重画图表
python -X utf8 tools/probe/grip_report.py --manifest dist/grip-report/manifest.json
```

每版各跑持续给油、松油、脚刹、S 键、关闭 ABS 的脚刹、失控后松油六组，测试版再跑失控后启动 TCS。单独复测可使用 `regression.py grip_foot` 等，并在 `grip_report.py --ids` 后列出选定的 13 个有效实例名。报告写入 `dist/grip-report`，包含版本、载具包和采样文件哈希。对照只更换 FlyMe，旧版也使用 Jagger 的渐进脚刹。

`grip.csv` 的 `tick=0` 为发出右转指令的客户端 tick，20 tick/s；同一行的读数为该次输入前的最新观测，包含网络与显示插值延迟。`wheel_tick` 是服务器四轮反馈时间戳，重复值代表沿用上一帧。`kmh` 为水平速度，`forward_mps` 是沿车头方向的带符号速度；`yaw` 是车头朝向，`slip_deg` 为侧滑读数。`fl/fr/rl/rr` 分别为左前、右前、左后、右后滑移率，正值空转，负值制动滑移；`lock_bits` 和 `contact_bits` 从低位起也是该顺序。`abs/tcs` 记录实际介入标志，`*_key` 为合成输入。比较轨迹以车身位置为准，不能用车头偏角直接推算转弯半径。

## FlyMe 26.76.149 测试分支 · 历史制动回归

使用 JDK 25 重新构建 Jagger、编译探针，并准备 HiOre 26.56.79、官方福特野马 65 和 FlyMe 测试分支的 standalone JAR。`turn_*` 从相同起点给油，分别保持油门、松油、脚刹或按 S 入弯，记录前轮抱死、ABS、偏航和车身位移。旧版原地空转只作对照，新的 `spin_hold` 和 `spin_tcs` 要求车辆在移动时恢复抓地。

```powershell
$env:LAB_SPIN_PR = (Resolve-Path '<FlyMe 26.76.149 standalone JAR>').Path
python -X utf8 tools/probe/regression.py turn_power turn_lift turn_foot turn_s wheel_assists pedals power_drift handbrake_drift countersteer spin spin_reference
Remove-Item Env:LAB_SPIN_PR
```

## PR #12 · API 1.10 专项复测

按下方说明准备沙箱并构建 Jagger、编译探针。将 `LAB_SPIN_PR` 指向 PR #12 的 FlyMe standalone JAR，单独运行以下场景。`wheel_assists` 用官方后驱野马在蓝冰上加速、独立脚刹制动、关闭接管，检查逐轮反馈、ABS/TCS 介入和遥测过期。`spin` 同时检查服务端失控状态及恢复。移除变量后 `pedals` 和 `race_hud` 可复测官方 1.9 回退。

```powershell
$env:LAB_SPIN_PR = (Resolve-Path '<FlyMe standalone JAR>').Path
python -X utf8 tools/probe/regression.py wheel_assists spin power_drift handbrake_drift pedals race_hud road_pad
Remove-Item Env:LAB_SPIN_PR
python -X utf8 tools/probe/regression.py pedals race_hud
```

## 两种安装范围

Jagger 客户端提供独立脚刹、交换键位、联动调校、侧滑预警和失控断连击。官方 FlyMe API 1.9 可直接使用这些功能。地面编辑器在高级项改动时提交 21 项高级设置，未改动则走兼容提交。官方 API 没有逐轮滑移率，不能从模型的轮胎旋转动画推导 ABS/TCS。

真实旋转和松散路面耗能是**服务端改动**。基线为 [FlyMe 76199fc](https://github.com/McooServers/FlyMetotheMcoo/tree/76199fc14476b1aaba6460935f19b08076754564)。路面阻力直接集成到 FlyMe 测试分支，姿态失控是另一个默认关闭的独立实验。Jagger 正常构建不包含 FlyMe 类。请使用独立测试实例；不要把实验版和正式版 FlyMe 同时放入 `mods`。

### 失控旋转 `flyme-spin.patch`

服务端 JVM 参数 `-Dflymetothemcoo.driftSpin=true`。只对正在请求动态漂移、接地且不在水或熔岩中的车辆生效。保留官方低速处理，水平速度超过 8 m/s 后逐渐引入过度转向；持续手刹或大油门、没有反打、侧滑达到 78° 且车身仍在向外旋转时切入失控滑行。滑行时保持世界空间惯性，摩擦和制动消耗动能，油门不能凭空补速。碰撞、退出接管等沿用 FlyMe 重置路径。

客户端只有车辆回放，无法拿到内部 `spinning` 标记。黄色预警和红色失控均为估算，可能比服务端判定早或晚。仪表显示的是锐角侧滑值，车身越过横向后这个数会重新变小。测试另查沿车头速度是否转负、倒车标志是否关闭以及最终能否停稳。

### 松散路面 `flyme-surface.patch`

由 FlyMe 服务端直接计算，无需开关或 Jagger。普通、轮式转向和特技驾驶复用轮高采样取得的支撑方块。每个受支撑的轮子贡献四分之一权重：沙砾、混凝土粉末取 1，沙类取 1.5，其余取 0。硬质混凝土、冰面、泥土与雨天不会仅因抓地力变化产生这项阻力。

每个 20 Hz 物理步，在动力计算前，沿水平速度的反方向减速。阻力大小（m/s²）为 `min(19, 路面权重 × 轮胎系数 × (0.8 × min(1, v / 4) + 0.024 × v²))`。越野胎系数 0.52，竞赛胎 1.12，其余 1。上限约每拍 0.95 m/s，静止时为零。这里的数值是游戏手感初调。驶回硬地后停止附加阻力，不补回已经损失的速度。

## 本地复现

需要 JDK 25、已准备的 Jagger 游戏沙箱和包含上述提交的 FlyMe Git 仓库。将 [官方发布页](https://github.com/McooServers/FlyMetotheMcoo/releases/tag/v26.70.137%2B26.2) 的本体、API、`public-example-packs.zip` 和 Fabric API `0.161.0+26.2` 放进 `.sandbox/deps`。测试脚本用控制器模拟设备时另需 `.sandbox/fa` 下的 YACL 和 MixinExtras 0.5.5。

```powershell
.\gradlew.bat --offline build
.\tools\probe\compile.ps1
python -X utf8 tools/probe/spin_lab.py '<FlyMe Git 仓库目录>'
python -X utf8 tools/probe/regression.py
python -X utf8 tools/probe/run.py gravel_stock gravel_native sand_native gravel_raw sand_raw gravel sand spin
```

`regression.py` 串行运行 18 个场景，核对每个沙箱的 Jagger JAR 与构建成品的 SHA-256。单项失败会继续跑其余测试，最后返回非零退出码。可追加场景名只复测指定项。旧 PR 用例需要 `26.69.135+26.2` 的本体，工坊和漂移试验需要官方示例包。

`power_drift` 全程不碰手刹；`handbrake_drift` 入弯时松油拉手刹 10 tick，再给油续漂。两项均使用官方后驱野马、关闭 ESC 和自动反打，在第 176–239 tick 检查连续侧滑并在出弯后检查回正。`spin` 只在实验宿主上运行，要求侧滑预警、车头方向速度转负、未挂倒挡、失控提示及滑停恢复。每次测试的按键、车速、侧滑角和服务端状态保存在各自的 `drift.csv` 中。输入列为当前拍设置的按键，遥测列来自回放，两者存在传输和插值时差。

`spin_lab.py` 校验官方本体 SHA-256，读取指定提交的源码，在临时目录应用补丁并运行 `SpinRegression`。仅将本地实验包写到 `.sandbox/spin/`，不改原始 JAR、游戏安装目录和上游仓库。`gravel_stock` 使用官方包，`gravel` 与 `sand` 使用路面分支，`_native` 和 `_raw` 后缀的场景完全不装 Jagger，分别使用原生 W 和固定满油门的 `requestDrift()` 提供方。`spin` 使用另含旋转补丁的实验包。路面测试使用官方野马，沿 Z 正方向全油门行驶，Z=120 由灰色混凝土切换到测试材质；记录车身越界后 0、10、20、30、40 tick 的速度。车头与前轮先于中心越界，第一条数据可能已经略低于进场速度。

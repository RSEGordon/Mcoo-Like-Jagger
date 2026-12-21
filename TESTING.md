# Mcoo Like Jagger 本地验收记录

## 3.0.0+26.2 · 控制、界面与车辆档案重构

2026-12-22，Minecraft Java 26.2、Java 25、Fabric API 0.161.0、HiOre 26.53.62。用 `build/libs` 的客户端成品在独立游戏目录运行，每次创建新存档。按键、鼠标和 Controlify 设备由探针模拟。以下编号对应本地 `.sandbox/runs/<场景>-<编号>/client.log`，不是多人服或实体手柄测试。

| FlyMe | 场景与运行编号 | 检查 |
| --- | --- | --- |
| 官方 26.67.133 | `official_tune-1797872726827` | 维护页提交，服务器回读漂移 0.25、前轴分配 0.50 |
| 官方 | `plane_feel-1797872771716` | 座舱、F5 前后视、Alt 环顾、缓回正；最终俯仰 −0.032° |
| 官方 | `heli_collective-1797872954699` | 总距起飞、悬停、开关菜单、鼠标周期变距、调平和下降；恢复悬停时总距 0.7501 |
| 官方 | `starship-1797872917659` | 空格起飞、横滚反打、巡航、加力、悬停、鼠标直控和自动降落；落地后位移小于 0.001 格 |
| 官方 | `key_priority-1797873224196` | 丢弃键和攻击键分发、物品栏和 F5、失焦后交还原版及恢复接管 |
| 官方 | `race_hud-1797873255336` | 漂移中 ESC 和反打介入，缺少四轮遥测时 ABS/TCS 不误报；关闭高级驾驶后挡位、RPM、红线和介入位全部清零 |
| PR 26.69.135 | `ui-1797872727016`、`ship_ui-1797872865777` | 改键冲突、Esc、鼠标侧键、Delete、相机滑块和航天器开关持久化 |
| PR | `garage_tune-1797872770273`、`road_tune-1797872819605` | 关闭高级驾驶后入口禁用、调校草稿保存、驾驶设置与调校隔离，短长齿比极速 23.69 / 32.31 m/s |
| PR | `road_pad-1797873019070` | 右杆环顾、后视、两种视角回中、动态距离、油门制动重叠和手动 1 → 2 → 1 |
| PR | `heli_pad-1797873086233`、`droplet_pad-1797873127141` | 直升机总距、悬停、脚舵和周期变距；航天器普通/特技切换、双摇杆、扳机和肩键反打 |

以上 13 个场景均使用 SHA-256 为 `d380d8d429e1d8b7ac4406f71c73b19e848d4f808de48bd2896451f046b097d9` 的客户端包。三个游戏实例并发时，`road_pad-1797872727017` 在第 33 tick 镜头未回中，`heli_collective-1797872823815` 在悬停阶段有一拍未取得旋翼遥测。单独复跑保留原断言，前者第 33 tick 偏航归零，后者完整通过。建议串行复现涉及渲染插值和遥测时限的场景。

`gradlew.bat --offline build --rerun-tasks` 运行四组断言与 `verifyMod`。新增 2.x JSON 兼容、保存失败后切车再切回、默认值与单车调校隔离检查。对照 `v2.5.1+26.2` 的 32 个键盘 ID、默认值、顺序，以及 61 个 Controlify 动作 ID、所属层和轴读取位置。

复现需要现有游戏沙箱、测试包和两个 FlyMe 工程的 standalone 构建；具体路径见 `tools/probe/run.py`。PowerShell 设置 `JAVA_HOME` 指向 JDK 25，构建后运行：

```powershell
.\tools\probe\compile.ps1
$env:LAB_CAMERA_FLY = '9'
Remove-Item Env:LAB_ADDON_VERSION -ErrorAction SilentlyContinue
$env:LAB_OFFICIAL = '1'
python -X utf8 tools/probe/run.py official_tune plane_feel heli_collective starship key_priority race_hud
Remove-Item Env:LAB_OFFICIAL
python -X utf8 tools/probe/run.py ui garage_tune road_tune ship_ui road_pad heli_pad droplet_pad
```

`run.py` 默认读取 `build.gradle` 的版本。飞船探针按当前操作先长按空格确认，再推进；从 `DESCENDING` 阶段检查服务端落地位置，避免把仍在制动的擦地当成停靠。以下 1.x 记录是历史环境，不能直接作为 3.0 的安装说明。

## 1.4.0 · 航天器

FlyMe 26.58.114、MC 26.2、JDK 25。设置 LAB_CAMERA_FLY=9，编译探针后运行 `python -X utf8 tools/probe/run.py starship droplet_pad droplet_speed droplet camera_roll ui ship_ui`。录制前设置 LAB_RECORD=true，使用 `python tools/probe/ship_video.py <starship运行目录名> <droplet_pad运行目录名>` 合成带输入的 10 fps 录像。使用测试实例内部合成键鼠和模拟 Controlify 设备。初次同步写图干扰测试，改为异步写盘。初次以接地标记判断画面落地时仍有姿态回放延迟，最终独立检查服务端位置和画面实际着地位置。

键鼠与模拟手柄录像对应 starship-1797446986588 和 droplet_pad-1797447040100。自动侧倾峰值 10.33°，恢复至 0.23°，接地后水平位移 0 格。普通模式速度检查和升降、倒飞菜单、2560×1415 飞机设置回归通过。ship_ui-1797447332344 使用 3840×2160 渲染目标并验证三个开关落盘。

## 1.3.3 · 轮式转向高速比例分配、全模式平滑反打与键盘转向提速

2026-12-17 使用 FlyMe `26.57.113+26.2` 与 Aerobatics `1.3.3+26.2`（`LAB_CAMERA_FLY=9`）在独立沙箱运行 `counter`、`wheels`、`drift` 与 `road_pad`：

- `Silvia S15` 25 m/s 满右切满左对照：FlyMe 轮式转向从单拍跳变 `+3.03° → +3.00° → −2.97°` 变为平滑过渡 `+3.03° → +1.45° → +0.25° → −0.86° → −2.34°`；普通驾驶首拍入弯由 `+2.08°` 提至 `+2.56°`；Aerobatics 键盘转向首两拍由 `+0.59° / +1.03°` 提至 `+0.85° / +1.84°`。
- `counter`、`wheels`、`drift` 与 `road_pad` 沙箱回归全部通过。

## 1.3.2 · 漂移跟随镜头平滑与 FlyMe 26.57.112 普通反打

2026-12-17 使用 FlyMe `26.57.112+26.2` 与 Aerobatics `1.3.2+26.2`（`LAB_CAMERA_FLY=9`）在独立沙箱运行 `counter`、`drift` 和 `road_pad`：

- `counter`：普通驾驶赛道野马满右切满左，第一拍顺势收束（`+0.57°`），第二拍转向另一侧（`−0.79°`），松手后车头稳定直行。
- `drift`：连续侧滑 185 tick、累计转向 515.0°；第三人称漂移跟随镜头峰值偏角 28.71°，全过程单 tick 最大跳变仅 2.13°，出弯恢复直行后镜头回归 0.00°。
- `road_pad`：模拟 Controlify 右摇杆第一/第三人称观察、RB 后视（−180°）、左摇杆 5% 回中残量（偏航变化 0°）均通过。

## 1.3.1 · 高速转向和回中

FlyMe 26.57.109，`LAB_CAMERA_FLY=9`，`road_pad` 模拟手柄先打 25% 方向再保留 5% 残量，稳定后车头变化 0°。`drift` 续漂 185 tick 通过。实体手柄未测。

## 1.3.0 · 双踏板与菜单

FlyMe 26.56.105，`LAB_CAMERA_FLY=9`。`road_camera` 偏移 1 格，玩家朝向 100°，打开背包与暂停界面再关闭，四次测量均保持车身视角及偏移。`camera_roll` 倒飞菜单回归通过。`road_pad` 模拟手柄满 RT 同时按 25% LT 时速度由 14.75 升至 18.77 m/s，满 LT 后降至 1.84 m/s，两个阶段发动机目标均为 1。`drift` 持续侧滑 185 tick 通过。

## FlyMe 26.55.104 · 漂移驾驶比例巡航

搭配 Aerobatics 1.2.3，`LAB_CAMERA_FLY=9` 运行 `road_pad drift`。模拟 RT 满扳机 100.8 km/h，降至半扳机后稳定在 63 km/h，松开继续减速。连续漂移 185 tick 和反打恢复通过。

## 1.2.3 · 手柄后视

FlyMe 26.54.104，`LAB_CAMERA_FLY=9`，`road_pad` 模拟右摇杆保持偏转时按住 RB。第一、第三人称均测得 −180°，松开恢复约 77.61°，松杆后为 0°。`droplet_pad` 回归通过。

## 1.2.2 · 地面相机

FlyMe 26.54.104，`LAB_CAMERA_FLY=9`，运行 `road_camera road_pad ui`。赛道野马前后视相对车身中线误差均为 0，基础俯角 10°，三轴偏移和归零通过。Controlify 模拟右摇杆水平偏转 77.61°，回中 0°。飞行设置回归通过。

## 1.2.0 · 地面漂移

使用 FlyMe 26.51.101、Fabric API 0.161.0，设置 `LAB_CAMERA_FLY=9`，编译探针后运行 `python -X utf8 tools/probe/run.py drift road_pad`。`LAB_ICE=true` 单跑 `drift` 可测蓝冰起步。地面页切换、空格手刹优先、烧胎、动力漂移、手刹松开后连续 185 tick 侧滑、反打恢复、第三人称偏角以及 Controlify 模拟设备的动作分发和倒车通过。草地和蓝冰起步同一采样时刻分别为 12.92 和 9.25 m/s。未测试实体手柄或公网联机。

## 1.1.1 · 恢复纯客户端附属与 Fly 26.49.100 轮式转向联调

2026-12-16 将轮式转向完整迁入 Fly `26.49.100+26.2`（`feature/wheel-steering` 分支），Mcoo Like Jagger `1.1.1+26.2` 恢复纯客户端形态（`environment: "client"`），并修复与新版 Fly 默认 `Z`/`C` 横移键的冲突误报。

在 Minecraft 26.2、Fabric Loader 0.19.3、Fabric API 0.161.0、Fly `26.49.100+26.2` 与 Aerobatics `1.1.1+26.2` 的独立沙箱中复测：

| 场景 | 实测结果 |
| --- | --- |
| 进入世界加载 Fly 已开启偏好，地面车停车右转 | 偏航 `0.0°`，位移 `0.0` 格 |
| 关闭轮式转向，保持停车右转 | 原地偏航 `+14.92°`，位移 `0.0` 格 |
| 重新开启，地面车前进右转 / 倒车右转 | 前进 `+54.14°`（3.35 格），倒车 `−88.53°`（8.62 格） |
| 赛道野马烧胎不打方向 / 打右方向 / 松手刹弹射 | 直线 `0.0°`；右打绕前轴转 `+149.06°`、前轴误差 `0.0072` 格、前轮满舵 `−40.00°`；弹射 `24.40 m/s` |
| 普通固定翼停车 / 滑行转向 | 停车 `0.0°`，滑行 `+15.89°`（2.28 格） |
| 特技固定翼停车 / 滑行转向 / 起飞 | 停车 `0.0°`，滑行 `+26.96°`（2.27 格），起飞后恢复空中偏航 |

使用 JDK 25 在项目根目录运行以下命令可复测：

```powershell
& .\tools\probe\compile.ps1
$env:LAB_CAMERA_FLY = '9'
python -X utf8 tools/probe/run.py wheels burnout ui
```

## 1.0.16 · 菜单期间保留特技镜头

在 Fly 26.43.80+26.2 独立沙箱中将水滴横滚至倒飞，打开创造背包和单人暂停菜单。两次打开期间，第三人称都保留了横滚姿态。背包内注入的鼠标位移和横滚键均未驱动机体，关闭菜单后恢复飞行输入。单人暂停超过正常遥测有效期时，镜头继续跟随冻结的机身姿态。

2026-12-16 扩展 `camera_roll` 回归测试。在打开背包和暂停菜单的同一 tick 内，先注入一笔尚未被飞控采样的鼠标位移。关闭背包 14 tick、解除暂停 17 tick 后，同一架水滴的偏航、俯仰、横滚与打开背包前的差值均小于 0.1°。随后注入新的鼠标位移并按住左滚键 8 tick，本轮实测三轴变化分别为 −9.68°、+8.08°、−21.83°。

使用已构建的 1.0.16、Fly 26.43.80+26.2 和 Fabric API 0.161.0+26.2，在备好水滴测试包的沙箱里复测。将 `JAVA_HOME` 指向 JDK 25 后，在项目根目录运行以下 PowerShell 命令。

```powershell
& .\tools\probe\compile.ps1
$env:LAB_CAMERA_FLY = '7'
python -X utf8 tools/probe/run.py camera_roll
```

## 1.0.15 · 第三人称横滚轴

在 Fly 26.43.80+26.2 独立沙箱中，让水滴带 0.5 格自定义竖向偏移横滚至倒飞。旧版 1.0.14 的机身中心从镜头基准下方约 1.1 格移到上方约 0.90 格。修复后，F5 前视和后视里机身都保持在镜头基准下方约 1.1 格。归零后，载具包自带的 0.6 格镜头高度也随横滚。

## 1.0.13 · 第三人称以载具中心为基准

Fly 26.43.80+26.2 的独立 Minecraft 沙箱将直升机驾驶座横向偏置 1.25 格。特技接管后，F5 前视和后视的默认镜头横向误差均为 0 格。三轴自定义偏移、墙壁遮挡、自由观察、偏移归零与第一人称位置均通过检查。

## 1.0.10 · Fly 航天器剖面与水滴

使用本地 Fly 26.43.79+26.2、Minecraft Java 26.2 和 Fabric API 0.161.0+26.2。水滴由服务端 `SPACESHIP` 剖面驱动。普通和特技的 Z/C 左右平移、空格起飞、空中悬停与左 Shift 落地均通过。普通模式 A/D 偏航，实测正向 45 m/s、加力 55 m/s、倒车 10 m/s，松开 W 后 1.45 秒内减速至零。

Controlify 4.1.0 的模拟设备经过真实动作分发和本地游戏。普通模式验证了左摇杆前后与偏航、LT/RT 降升。特技模式验证了左摇杆平移、右摇杆偏航与俯仰、LB/RB 双向横滚以及两侧扳机。两套手柄映射也用 Fabric API 0.159.0+26.2 复测通过。原版 Q 和鼠标左键的冲突测试通过，独立的背包键与 F5 可用。原版 26.2 客户端在回环专用服务器上进服并骑乘了水滴的 `minecraft:happy_ghast` 代理。

设置 `LAB_CAMERA_FLY=6`，重新生成夹具并编译探针后运行 `python tools/probe/run.py droplet_pad key_priority droplet droplet_speed pad` 可复测。测试使用独立实例和模拟手柄。

## 1.0.9 · 鼠标俯仰与水滴原型

Fly 26.40.74+26.2 和 Fabric API 0.160.0+26.2 的独立沙箱中，固定翼通过鼠标完成回环，直升机的第三人称镜头随机身俯仰。Alt 可以水平环顾，普通鼠标操作恢复后继续向飞控提交俯仰。用 Fly `.aerobatics.2.camera.1` 和 Fabric API 0.159.0+26.2 复测了直升机镜头和偏航。

水滴用原生 `HELICOPTER` 剖面，首次驾驶默认进入特技模式。空格起飞，松开后辅助悬停，持续按左 Shift 回到地面。关掉水滴特技后，A/D 左右偏航，W/S 前进和后退。沙箱测得按住 W 约一秒时速度 43.2 m/s，松键 1.45 秒后为 0.13 m/s。加力使用 Fly 机库开关流程。

在 1.0.9 源码下用 `tools/packs/generate.py` 生成夹具，编译沙箱探针，设置 `LAB_CAMERA_FLY=5` 后运行 `python -X utf8 tools/probe/run.py droplet droplet_speed body_loop rotor_look plane_feel` 可复测。

## 1.0.8 · 座舱镜头对正与 Controlify 摇杆曲线

在与当前游戏日志一致的 Fly 26.40.74+26.2、Fabric API 0.160.0+26.2 上验证。接管前将第一人称镜头偏离机头 62° 并低头 42°。启用后偏航误差归零，俯仰随机身，Alt 水平环顾后松开也会对正。Fly `.aerobatics.2.camera.1` 与 Fabric API 0.159.0+26.2 复测通过。

操控参数中的摇杆曲线滑块保存并重新读取了 +0.50。Controlify 模拟设备的半杆输入，在 +1 和 −1 下分别为 0.125 和 0.75，扳机仍为 0.5。实测覆盖动作分发和设备释放。实体手柄未参与测试。

## 1.0.7 · 直升机镜头俯仰锁定

使用 Fly `.aerobatics.2.camera.1` 的沙箱客户端，验证直升机已采用机身俯仰。单独上下移动鼠标，实际相机视线的 Y 分量变化为 0。Alt 可左右环顾，相对俯仰仍保持。另用 Fly `.38.71` 验证直升机抬头至约 138° 时，F5 后视继续跟随，并通过独立横移及完整横滚回归测试。本次沿用现有服务端飞控协议。

## 1.0.6 · 飞行输入惯性与驾驶键位优先

使用 Minecraft Java 26.2 和 Fly `.aerobatics.2.camera.1` 的隐藏实例。单元断言覆盖油门、俯仰、横滚与横移的渐进输出、反向先减速、对向输入抵消、手柄模拟量收敛及接管释放后的清零。

把滚转分别改绑到 Q 与鼠标左键后，运行内的键位分发仅触发飞行，原版丢物品与攻击键均未收到该次动作。未重叠的背包及 F5 保留原来的分发。失去焦点或关闭特技模式后，Q 恢复丢物品。飞行和手柄测试记录随本地验证日志交付。

固定翼起飞、F5 镜头跟随及辅助回正复测通过。Controlify 使用模拟设备完成分发、飞行与退出测试。另用 Fly `26.38.71+26.2` 复测直升机左右横移、松键短暂制动与完整横滚。

## 1.0.5 · 直升机连续特技与独立横移

2026-12-12，Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.159.0+26.2，发布包使用 Fly 26.38.71+26.2。飞行场景使用独立世界、合成鼠标与按键、隐藏窗口。手柄使用 Controlify 的真实动作分发和模拟设备数据。

| 场景 | 结果 |
| --- | --- |
| 直升机俯仰、横滚和 F5 | 抬头达到约 137°，可反向拉回。横滚 376.5°，后视镜头同步倒转。 |
| 独立横移 | 在侧倾推力为零的测试载具上向右移动约 9.14 格，松键后再移动约 1.98 格便稳定，可以接着向左移动。左右移动时机头和横滚角稳定。 |
| 鼠标 | 新版直升机快速反复右移累计偏航约 26°，最后 38 tick 航向不漂移，也没有反转。沿用旧版 Fly 时，兼容路径行为正常。上下移动鼠标都只改变视线。 |
| 设置和 Controlify | 十个键位框、冲突提示、键鼠重绑和镜头参数保存通过。Controlify 模拟设备的 0.625 横移轴保持 0.625，摇杆归零后输出归零。 |
| 固定翼镜头与回正 | 进入特技模式前主动低头 42°。接管后相对机身的镜头俯仰回到 0°。机身抬头时第一人称、F5 后视、F5 前视均跟随。Alt 环顾只接受水平输入。从约 28° 抬头恢复时，辅助在前 5 tick 回正约 0.39°，最终俯仰残差约 0.02°。 |
| 原版客户端 | 零模组 Java 26.2 客户端连入装 Fly 26.38.70+26.2 的独立专用服，并骑乘了直升机使用的原版代理实体。26.38.71 的镜头锁定属于客户端功能。 |

Fly 的单测、文档校验及 API 与发布包审核通过。设置 `LAB_CAMERA_FLY=3` 后，可运行 `python -X utf8 tools/probe/run.py plane_feel body_loop helicopter_axes rotor_look ui pad`。设为 `2` 可重测旧 Fly 的 `rotor_look`。测试日志和截图位于交付目录的 `evidence/helicopter-aerobatics/`。

## 1.0.4 · FlightAssistant 俯仰与鼠标松手后的偏航

2026-12-12，独立 Minecraft Java 26.2、Fabric Loader 0.19.3、Fabric API 0.159.0+26.2。继续使用 Fly 26.37.69+26.2.aerobatics.2。玩家当前安装的 Elytra Flight Simulator 内嵌 FlightAssistant 3.2.0，内嵌 JAR 与测试所用的独立 FA 文件哈希一致。

| 场景 | 结果 |
| --- | --- |
| 第一人称 FA 俯仰梯 | 实际绘制时采用的角度从水平 0°，变到抬头 +23°（机身约 +23.5°），再到低头 −18°（机身约 −18.17°）。投影地平线从屏幕坐标 194 移到 311 和 102。 |
| 第三人称后视 | 抬头时 FA 的俯仰梯读取 +23°，地平线投影移到 311。 |
| 第三人称前视 | 投影随前视镜像变化。FA 3.2.0 在镜像视角自带隐藏俯仰梯的逻辑，本次沿用。 |
| 旋翼鼠标松手 | 快速连续向右输入后，飞机同向转过约 59.15° 并停止。最后 38 个客户端 tick 的航向差为 0°。上下移动鼠标仍只调整镜头。 |
| Controlify | 模拟手柄输入、飞行、自由观察、GUI 和接管释放通过。实体手柄未参与测试。 |

FA 俯仰梯的选线和投影均读取实际相机方向。兼容注入局限在 FA 的显示代码及其渲染角度函数，原有玩家方向和 FA 自动飞行的原始角度读取保持原样。松鼠标后有约 0.1 秒的采样宽限，随后偏航差每 tick 保留 92%，约 0.4 秒减半。世界轴和机身轴都使用此策略。持续按住手柄偏航方向时仍连续输入。

运行 `LAB_CAMERA_FLY=2` 和 `LAB_FA=1` 的测试配置，执行 `python -X utf8 tools/probe/run.py fa_pitch`。偏航和手柄场景将 `LAB_FA` 改为 `0`，运行 `rotor_look pad`。照片、实际 HUD 选线日志和构建摘要在 `evidence/fa-yaw/`。本次更新仅涉及附属客户端，已有 Fly 和服务端可以继续使用。下文保留旧版本记录。

## 1.0.3 · 机身轴回环、旋翼视角和键盘缓动

2026-12-12，Minecraft Java 26.2，Fabric Loader 0.19.3，Fabric API 0.159.0+26.2。测试在独立客户端和本地集成服务器执行。原始记录位于 `evidence/body-controls/`。

| 场景 | 检查 |
| --- | --- |
| 双端机身轴协商 | 客户端和服务端使用 `26.37.69+26.2.aerobatics.2`，确认固定翼取得连续俯仰能力。 |
| 向上回环 | 测试机累计转过约 364.7°，全程在空中，高度跨度约 72.5 格，航迹返回约 16.5 格。F5 后视的镜头经过倒置。 |
| 侧倾后俯仰 | 滚转后单独俯仰，前后机翼轴的单位向量点积接近 1，同时机头转过相应角度并有侧向变化。 |
| 旋翼纵向环顾与快速偏航 | 鼠标纵向只移动镜头。连续模拟快速横移后，航向持续朝输入方向转动。 |
| 偏移设置 | 验证 F5 前视、后视、侧墙碰撞、归零和滑杆保存。 |
| 键盘与 Controlify | 名义上按下 3 tick 达到满输入、松开 2 tick 归零，同向保持线性、反向立即起步。单元测试核对模拟量，实际游戏用模拟手柄输入完成联调。 |
| 原版 Fly 回退 | 原版 26.37.69 上验证既有的三轴接管、自由观察、释放和碰撞。新版机身轴依赖双方协商。 |

Fly 公开源码基线是标签 `v26.37.69+26.2`，提交 `1f28b5d4690303a34591c3c208a20d9030432e48`。在附带的 Fly 源码目录使用 Gradle 9.9.3 和 Java 25 构建。

```powershell
.\gradlew.bat '--project-prop=mod_version=26.37.69+26.2.aerobatics.2' :flymetothemcoo-api:verifyApiJar :flymetothemcoo-adapter-262:verifyReleaseJar
```

复制构建后的 Fly standalone JAR 到 Aerobatics 的 `.sandbox/game/mods`，设置 `LAB_CAMERA_FLY=2`。按 README 准备本地测试资源，构建附属并编译测试桩后，可运行 `python -X utf8 tools/probe/run.py body_loop rotor_look camera_offsets ui pad`。原版 Fly 场景设置 `LAB_CAMERA_FLY=0`。

Fly 原有的高级输入、飞行求解和姿态回放测试共 50 项通过。回环数据来自受控固定翼测试包。实际回环半径和高度余量受载具、速度、油门和原有高度上限影响。此轮未接入实体手柄、FA 仪表或公网服务器。下文为历史版本记录。

## 1.0.2 · 第三人称位置偏移

2026-12-12，在独立的 Minecraft Java 26.2 沙箱测试。Fabric Loader 0.19.3、Fabric API 0.159.0+26.2、HiOre 26.53.62+26.2。对比 Fly 原版 26.37.69 和本地相机构建 26.37.69+26.2.camera.1。完整结果位于 `evidence/camera-offsets/`。

| 场景 | 验证结果 |
| --- | --- |
| F5 后视与前视 | 从各自零偏移的相机位置分别实测右 4、上 2、远 3 格，偏移与两个视角各自的镜头方向一致。 |
| 遮挡 | 侧墙与合成后的镜头路径相交时，镜头向驾驶位收近约 7.74 格，移除墙后恢复所设位置。 |
| 第一人称、自由观察与归零 | 第一人称应用前后的相机位置一致。按住自由视角键临时退出偏移，松开恢复。三轴设零恢复后视基准。 |
| 兼容带接口的 Fly | 1280×768 打开设置，拖动三条滑杆后保存的值为 +4、+4、+8 格。退回并重新开启界面后显示相同数值。 |
| 兼容原版 Fly 26.37.69 | 854×480 下偏移控件禁用并显示说明。键位可改绑，原有特技接管、释放和相机碰撞用例通过。 |

Aerobatics 的控制器、配置和模拟手柄单元任务通过。Fly 的构件校验与文档校验通过。该轮专门验证镜头位置，未对相机构建复测实体手柄、FA 仪表或公网联机。下面的测试是此前版本的记录。

### 相机构建的复现

源码包含 Aerobatics 及 Fly 26.37.69 的对应源码。Fly 基线为标签 `v26.37.69+26.2`，提交 `1f28b5d4690303a34591c3c208a20d9030432e48`。该本地构建使用额外的 `camera.1` 构建标识。用 JDK 25 和 Gradle 9.9.3，在 Fly 源码目录运行：

```powershell
.\gradlew.bat '--project-prop=mod_version=26.37.69+26.2.camera.1' :flymetothemcoo-api:verifyApiJar :flymetothemcoo-adapter-262:verifyReleaseJar
```

把 Fly standalone JAR 复制到 Aerobatics 项目内的 `.sandbox/game/mods` 后，设置 `LAB_CAMERA_FLY=1`，运行 `python -X utf8 tools/probe/run.py camera_offsets ui` 可重现前后视、碰撞和配置测试。原版 Fly 场景使用 `LAB_CAMERA_FLY=0`。启动前须按 README 使用 `--test-assets` 并重新运行 `tools/probe/compile.ps1`。

## 1.0.1 · Fly 26.37.69+26.2

2026-12-12，在 Minecraft Java 26.2、Fabric Loader 0.19.3、Fabric API 0.159.0+26.2 和 HiOre 26.53.62+26.2 上，使用用户提供的 Fly JAR 构建并联调。

- Fly JAR 的 SHA-256 为 `b0ab3a25a6937c305a6ef8765da89dbc9ee3ce9ecd2f817c9690b8a138e02556`，附属为 `b814b9f8a3dee949933179d99dea6af7dc5b1a3250c2d2890998feb3f723fa46`。测试实例逐个核对加载版本与 JAR 哈希。
- 编译使用 Fly 26.37.69+26.2 自带的公开 API。现有入口与控制器调用通过编译。附属代码与此前版本的字节码一致，运行包的差异为版本元数据与 NOTICE。
- HiOre 改绑及 Controlify 4.1.0 的模拟摇杆、飞行、自由观察和退出接管通过。实体控制器未测试。
- 相机生命周期通过，覆盖第三人称遇墙缩进、自由观察、菜单、失焦、换机和断开会话。固定翼累计横滚 543.0°，辅助回正误差最大 0.0081°。FlightAssistant Continued 3.2.0 在第一人称、第三人称后视和前置通过姿态数据检查。
- 无风直升机在扰动后 140 tick 恢复悬停，末段距松键时客户端位置最大 0.0303 格。有风旋翼机分别为 138 tick 和 0.0829 格。
- 一轮直升机测试在世界刚加载时记录到 Fly 控制包限流，起飞后短暂丢失驾驶遥测并重新接管。预热 120 tick 后用相同 JAR 复测。首次未通过的记录也保存在 `evidence/fly-26.37.69/issues/`。
- 本轮日志、CSV 和截图位于 `evidence/fly-26.37.69/`。下文的旧服回退以及其他历史场景记录可在 `Mcoo-Aerobatics-1.0.0-tests.zip` 中核对。

## 历史回归 · Fly 26.36.68 与 Fabric API 0.159.0+26.2

2026-12-12，将附属元数据中的 Fabric API 下限改为 `>=0.159.0`，MC 仍为 26.2。客户端压缩包附带 0.159.0+26.2。已装同一 MC 版本的较新兼容版无需降级。Fabric API 的 [官方 Maven 构件](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.159.0+26.2/) 已通过 SHA-256 校验。

- 该轮附属 JAR 的 SHA-256 为 `33b5918900232abc17fc0c1f7b8717991ddae22f17e634de28673e2a5af16474`。与下方 0.161.0 基线构建逐项比对，仅 `fabric.mod.json` 和 `NOTICE` 不同，所有 Java 类字节一致。
- Gradle 强制重新编译，编译路径只使用 0.159.0 对应的 43 个 Fabric API 模块。控制器、设置、手柄混合输入及 JAR 验证任务全部通过。
- 三次独立启动均核对加载日志和 JAR 哈希，运行目录中只有一个 Fabric API。HiOre 改绑、Controlify 4.1.0 模拟输入和飞行、FlightAssistant Continued 3.2.0 固定翼测试通过。固定翼累计右滚 543.0°，辅助回正验证区间的最大绝对误差为 0.0651°。未使用实体手柄。
- 本轮记录位于 `evidence/fabric-0.159.0/`，含构建摘要、日志、截图和飞行 CSV。在解压测试包后，可用 `python -X utf8 tools/probe/analyze.py --runs dist/evidence/fabric-0.159.0/runs --strict ui airplane` 核对。手柄场景见该目录下 pad 运行日志内的 `[PAD] PASS`。
- 本轮只复测上述场景。下面的旋翼悬停、旧服、失焦及镜头碰撞等详细数据保留原 0.161.0 测试环境标记。

## 原始完整基线 · Fabric API 0.161.0+26.2

2026-12-12，Windows x64，Minecraft Java 26.2，JDK 25.0.5.1，Fabric Loader 0.19.3，Fabric API 0.161.0+26.2。Fly 26.36.68+26.2 来自 [8d71344](https://github.com/McooServers/Fly-Me-to-the-Mcoo/commit/8d71344735aa632af2ecbc051ebfb1c0b3c32907)，HiOre 26.53.62+26.2 对应 [ad33139](https://github.com/GeminiAlpha-1/HiOre/tree/ad3313970f25fe7c2897e8c5668644582d1822c9)。本次采用独立客户端目录和本地集成服。未连接公网服，未使用实体手柄。

原基线附属 JAR 的 SHA-256 为 `2a954e49796454d23bcf17dd59f6b0deff779e4e5eeb4839f5c8241166f61d8d`。测试压缩包中 `evidence/summary.json` 列出每组运行目录、附属哈希和逐项判据，`evidence/runs/` 保存筛选后的日志与逐 tick 原始 CSV。另见 `evidence/issues/` 中一次未通过的固定翼记录。

## 运行隔离与构建

- 项目内 `.sandbox` 保存独立 Java 副本、缓存、类库、资源和每次新建的 `runs/<场景>-<时间戳>`。游戏使用临时离线身份、空音频、独立游戏目录、低优先级、JVM 可见处理器数 3、堆上限 2304 MiB，常规测试上限 30 FPS。独立目录仍与前台共享 CPU、内存和显卡。
- 测试桩在渲染前拦截窗口显示，日志核对 `GLFW_VISIBLE=0`。按键、相对鼠标、焦点变化和手柄样本由测试实例内部注入，避免系统级输入和真实设备占用。离线测试日志可能出现身份服务与 Realms 无法连接。仅旧服组合在本机 127.0.0.1 开临时端口，连接后关闭监听。
- Gradle 9.9.3 的 `build` 通过。独立断言任务包括 11 组飞行控制场景、设置持久化与异常值、手柄混合和释放。常规 JUnit 任务已禁用。附属包检查通过，未嵌入 Fly API、游戏类、Controlify、其他依赖或测试桩。主模组的 `verifyApiJar` 与 `verifyReleaseJar` 通过。
- 自动测试使用 `tools/packs/generate.py` 生成的标记载具。它们用于控制变量，不代表玩家实际使用的所有载具。测试时开启 Fly 开发指令以生成、回收载具和耗尽燃料。正式附属不依赖开发指令，不修改主模组代码。

## 设置与操控

| 场景 | 观察 |
| --- | --- |
| 未装附属、安装后默认关闭 | 对照端可登机。装有附属时默认不开启，未捕获鼠标。单独开启总开关即可接管。 |
| HiOre | 实际打开 Fly 机库，核对切换器注册表内仅有一个 Aerobatics 入口，经注册表和单独快捷键打开设置。八个字段均为 OreKeybind。验证 W 冲突、Esc 取消、鼠标侧键、Delete 清空。 |
| 小窗口和持久化 | 在独立进程载入上次保存的已开启配置，显示等待登机。1280×768 和 854×480 均能显示全部字段，小窗口中文像素较密，推荐使用大窗口。 |
| 释放与恢复 | 菜单、模拟失焦、自由观察、优先提供方争用、换机、热键开关、断线和 R 下机均检查了接管状态。飞艇与四旋翼交还 Fly。 |
| 相机 | 第三人称后视，空旷、放置石墙、移除石墙时测得相机与载具的水平距离 8.25、2.504、8.25 格。相机由 Fly 控制。 |
| 旧主模组 | 无附属的 Fly 26.35.67 集成服接入新客户端。协商结果 `independentAxes=false`，显示三轴通道不可用，未捕获鼠标，原有控制仍可用。原生飞行移动 32.566 格，航向变化 35.973°。 |

**Controlify** 使用客户端元数据版本 4.1.0+mc26.2、YACL 3.9.7 和 MixinExtras 0.5.5。八个默认半轴按 0.625 输入，验证正负方向、混合输入、键盘优先、断连、代理快捷键和自由观察。通过真实 Controlify 动作分发和集成服飞行时，测试机高度增加约 20.97 格，俯仰 8°、横滚 12°、航向改变约 17.91°。测试桩在 SDL 初始化前关闭设备扫描，替代硬件输入。实体手柄识别、具体型号死区、震动、实际手感和用手柄逐项操作界面均未验证。

**兼容性记录** 在 Loader 0.19.3 随附 MixinExtras 0.5.4 的组合下，首次 FA 联调在进入世界前发生 `ContainerEventHandler` 变换异常。沙箱单独加载 0.5.5 后可正常启动。FA 和 Controlify 分别进行联调，未同时装入同一测试实例。基础四个模组无此额外要求。

## 固定翼、相机和 FlightAssistant Continued

联调用 FlightAssistant Continued 3.2.0、Architectury 21.0.3、Fabric Language Kotlin 1.13.13+kotlin.2.4.10、YACL 3.9.7 和 MixinExtras 0.5.5。在沙箱的 FA 配置里启用水平仪和俯仰梯。测试读取实际 FA 的仪表状态与横滚值，并截取游戏画面。

辅助关闭时右滚累计 543.0°，松键保持 -177.00°，保持段最大漂移 0.000°。开启辅助后第 356 至 365 tick 俯仰及横滚的最大绝对误差为 0.0423°。再次人工干预并松开后，两轴末值的最大绝对误差为 0.0250°。鼠标右移、反向、自由观察、再次右移四阶段的航向变化依次为 +36.03°、-54.01°、+0.00°、+17.72°。

| 视角 | 相机方向误差中位数 | FA 就绪采样 | 持续横滚时 FA 与同 tick 遥测差的绝对值中位数 |
| --- | ---: | ---: | ---: |
| 第一人称 | 0.912° | 49/49 | 1.980° |
| 第三人称后视 | 0.000° | 8/8 | 1.980° |
| 第三人称前置 | 0.991° | 9/9 | 2.010° |

相机误差比较渲染帧的前向量和上向量与上一采样姿态，取每帧较大的夹角后求中位数。前置视角对 FA 横滚做镜像符号转换。FA 的就绪计数涵盖全部记录，误差只统计持续横滚的有效区间，剔除切换瞬间和自由观察。截图中第一人称及后视可见水平仪和俯仰梯，前置视角有滚转数值，但该帧没有显示中央俯仰梯，不能据此保证所有视角始终绘出仪表。图像见 `evidence/fa-*.png`。

**已知边界** 在另一次新世界启动后约一秒就开始测试的运行中，Fly 服务端记录两次每秒 25 包限流警告。客户端第 116 到 128 tick 缺少独立轴能力，附属释放控制，第 130 tick 重新接管。该轮累计右滚 165°，未通过连续横滚判据。两件事同时出现，日志不足以证明单一原因。复测让世界预热 120 tick，通过了相同的检查，未修改附属、Fly 限流或验收阈值。遥测中断时无法保证横滚连续。没有进行全帧率矩阵、高延迟公网或长时间压力测试。

## 悬停数据与风的来源

任务书第 6 节要求对比无风与有风。Fly 的 [AirPhysicsSolver](https://github.com/McooServers/Fly-Me-to-the-Mcoo/blob/8d71344735aa632af2ecbc051ebfb1c0b3c32907/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/AirPhysicsSolver.java#L444-L453) 在空中根据载具属性 `wind`、速度、质量和时间施加扰动。强度项为 `(0.015 + 每 tick 速度) × wind`，影响俯仰、偏航和水平速度。0 和 0.025 是本次在专用测试包中选取的系数，均无风速单位。附属未采集气象数据，也未改动已有载具包。

从地面手动起飞，第 126 tick 松开上升键。第 386 至 391 tick 同时按 W、A、空格施加扰动，第 392 tick 松开，第 422 tick 将目标航向向右调整 75°。第 792 tick 耗尽燃料，随后用 R 下机。表中时间以客户端 tick 计，稳定判据包含连续 20 次合格采样。位置为末 100 tick 相对第 392 tick 客户端插值位置的最大三维距离，无法由该记录直接读取服务端真实锚点。

| 机型 | wind | 首次稳定 tick | 扰动后稳定 tick | 最大距离（格） | 最大绝对垂速（格/tick） | 断油后暂停 tick |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| 直升机 | 0 | 128 | 144 | 0.075003 | 0.0000086 | 2 |
| 直升机 | 0.025 | 130 | 144 | 0.047093 | 0.0000079 | 2 |
| 旋翼机 | 0 | 122 | 137 | 0.035830 | 0.0000063 | 3 |
| 旋翼机 | 0.025 | 119 | 133 | 0.052433 | 0.0000074 | 2 |
| 直升机，缺少侧向推力 | 0 | 130 | — | 0.546000 | 0.0000097 | 2 |

取消直升机侧向推力后，第二次捕获无法收敛，辅助显示能力受限并只做姿态稳定。表中的长横线表示未达到悬停判据。API 1.1 未提供转速读数，附属只能依靠操纵历史和实际升力迹象保守判断。独立验证工具连接未修改的 Fly 核心求解器，在 1,300 组冷启动组合中，未发生引擎目标小于 1 时开始捕获的情况。此项为求解器测试，见 `tools/simulation/HoverSimulation.java` 和 `evidence/solver.csv`。

## 复现与版本说明

以下脚本使用当前下限 0.159.0。历史 0.161.0 结果沿用当时的原始记录，复查时可直接读取对应归档。

先按 README 准备 JDK 25、游戏依赖并使用 `--test-assets`，然后构建附属。PowerShell 中设置 `JAVA_HOME` 指向该 JDK。在 `.sandbox/fa` 放置上文列出的 FA 及其四个依赖，YACL 文件名需包含 `yet_another_config_lib`，MixinExtras 文件名为 `mixinextras-fabric-0.5.5.jar`。旧服测试另需 `.sandbox/deps/flymetothemcoo-26.35.67+26.2.jar`。如无对应依赖，可跳过可选场景。

```powershell
& .\tools\probe\compile.ps1
$env:LAB_FA = '0'
$env:LAB_SIZE = '1280x768'
$env:LAB_RELOAD = '0'
python -X utf8 tools/probe/run.py baseline lifecycle ui helicopter helicopter_wind rotorcraft rotorcraft_wind helicopter_nostrafe
$env:LAB_FA = '1'
python -X utf8 tools/probe/run.py airplane
$env:LAB_FA = '0'
python -X utf8 tools/probe/run.py pad
$env:LAB_SIZE = '854x480'
$env:LAB_RELOAD = '1'
python -X utf8 tools/probe/run.py ui
python -X utf8 tools/probe/legacy.py
python -X utf8 tools/probe/analyze.py --strict baseline ui airplane helicopter helicopter_wind rotorcraft rotorcraft_wind helicopter_nostrafe
```

分析工具按场景取最新完整记录，需同时检查运行目录名及跳过的记录。用 `--runs dist/evidence/runs` 可复核本次归档的 CSV 和日志。生命周期、手柄和旧服测试由各自的 Java 测试桩执行断言并打印结束标记。测试桩仅供沙箱使用，不要把 `.sandbox/game/mods` 直接复制到玩家实例。

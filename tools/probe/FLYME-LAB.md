# Jagger 3.1 地面实验 · FlyMe 26.70.137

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

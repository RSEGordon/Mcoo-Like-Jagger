# Mcoo Like Jagger 开发参考

[操控设计](#操控设计) · [车辆动力学文献](#车辆动力学文献) · [源码与引擎文档](#源码与引擎文档) · [FlyMe 对照](#flyme-对照) · [复测入口](#复测入口)

这里收录从 Mcoo Aerobatics 到 Jagger 开发时查过的游戏、论文、技术手册和源码。游戏用来描述想要的操控感，论文和源码帮助解释现象。标为「补充」的材料是整理时新增的延伸阅读。当前按键、版本要求和安装方式见[玩家指南](README.md)。

**职责分工**　[FlyMe](https://github.com/McooServers/FlyMetotheMcoo) 在服务端计算载具运动和轮胎受力，通过公开 API 提供姿态及四轮遥测。Jagger 在客户端处理输入、驾驶辅助、模拟挡位和仪表。[HiOre](https://github.com/McooServers/HiOre) 提供设置界面和模组中心。给 FlyMe 维护者的文献、代码位置和复测方法也整理在 [FlyMe #16](https://github.com/McooServers/FlyMetotheMcoo/issues/16)。

## 操控设计

### 地面驾驶

**《极限竞速：地平线 5》**　[Forza 官方调校指南](https://support.forza.net/hc/en-us/articles/4409761195923-FH5-Wheel-Setup-and-Tuning)中的 Steering Axis Deadzone 和 Steering Linearity 解释了中心死区和转向行程。调校时，我们先看轻推摇杆能否微调，再看满舵反打时能否先卸掉原方向的转向量。这份指南针对方向盘。我们通过回放调整了键盘输入的渐进速度、摇杆曲线和回中速度。

[早期路测与转向调整](https://github.com/RSEGordon/Mcoo-Like-Jagger/blob/1d77c0c611a079da734c6ad72c84d18e335106ac/DEVLOG.md#L130-L143)记录了高速转向和反打的对照试验。相关实现见 [PilotAxes](src/main/java/dev/mcoo/aerobatics/input/PilotAxes.java) 的键盘输入、[RoadControl](src/main/java/dev/mcoo/aerobatics/control/RoadControl.java) 的摇杆映射和 [FlyMe 转向改动](https://github.com/McooServers/FlyMetotheMcoo/pull/5)。接口沿革见[地面特技接口早期草案](FLYME_GROUND_API.md)和 [FlyMe 驱动布局 PR](https://github.com/McooServers/FlyMetotheMcoo/pull/10)。

### 固定翼与直升机

| 当时的问题 | 参考资料 | 在 Jagger 里看什么 |
| --- | --- | --- |
| 轻推能不能微调，拉满还能不能做特技？ | [《战地 6》载具设置](https://help.ea.com/en/articles/battlefield/battlefield-6/vehicles-guide/)把飞机和直升机的灵敏度分开。[《微软模拟飞行》SDK](https://docs.flightsimulator.com/html/Developer_Mode/Aircraft_Editor/Tabs/The_Flight_Model_Tab.htm) 的 Elevator / Aileron Elasticity Table 说明舵面响应怎样随空速改变。 | [FlightController](src/main/java/dev/mcoo/aerobatics/control/FlightController.java) 与 [MouseAxisController](src/main/java/dev/mcoo/aerobatics/control/MouseAxisController.java)。区分输入曲线、松杆后的回正和机体自身的气动响应。 |
| 总距、脚舵、俯仰和横滚怎样分配？ | [《武装突袭 3》输入动作表](https://community.bohemia.net/wiki/Arma_3%3A_Input_Actions)的 Helicopter Movement 项，以及[《战地 2042》飞行按键](https://www.ea.com/able/resources/battlefield-2042/xbox-series-sx/controller-edit-controls)。 | [HelicopterControls](src/main/java/dev/mcoo/aerobatics/integration/HelicopterControls.java) 负责输入映射，[HeliPilot](src/main/java/dev/mcoo/aerobatics/control/HeliPilot.java) 处理总距和姿态指令。 |
| 松杆时该回平，还是停在原地？ | 《DCS：黑鲨 2》[中文手册的自动驾驶面板](https://www.digitalcombatsimulator.com/upload/iblock/0a4/yhhndabzh6j7gqwpjdxcfwcullinxq22/DCS_BS2_Flight_Manual_CN.pdf#page=145)与[英文手册的悬停指示](https://www.digitalcombatsimulator.com/upload/iblock/dfc/DCS%20BS2%20Flight%20Manual%20EN.pdf#page=117)，以及 [Nuclear Option 的 SAH-46 Chicane 操作说明](https://nuclearoption.wiki.gg/wiki/SAH-46_Chicane)（社区 Wiki）。 | 看 [HeliPilot](src/main/java/dev/mcoo/aerobatics/control/HeliPilot.java) 如何分别处理姿态恢复、悬停和紧急救机。机身已经回平时，水平速度仍可以保留。 |
| 怎样表现重量感和刹停距离？ | [《Squad》V2.0 飞行模型更新](https://store.steampowered.com/news/app/393380/view/3055100754890071937)与[《Heliborne》机型介绍](https://store.steampowered.com/app/433530/Heliborne_Collection/)。 | 我们用这两款游戏讨论不同机型的惯性。可用 [HeliCheck](tools/probe/java/lab/HeliCheck.java) 跟踪松杆回平和紧急恢复时的水平速度。 |

电影《遗落战境》里，飞行器从平台边缘后仰离场。这个动作让我们开始关注大仰角下的镜头跟随。参见 [Daniel Simon 的 Bubbleship 设计页](https://danielsimon.com/film-design/oblivion/)和[直升机视角的三次调整](https://github.com/RSEGordon/Mcoo-Like-Jagger/blob/1d77c0c611a079da734c6ad72c84d18e335106ac/AEROBATICS-DEVLOG.md#L130-L169)。

### 航天器

设计水滴时，我们把《无人深空》中的转向、航迹修正和悬停分开研究。

- [Atlas Rises 1.37](https://www.nomanssky.com/2017/09/atlas-rises-patch-1-37/) 介绍鼠标拉绳转向。Jagger 允许在拉绳和鼠标直控之间切换，见 [ShipPilot](src/main/java/dev/mcoo/aerobatics/control/ShipPilot.java)。
- [Endurance](https://www.nomanssky.com/endurance-update/) 的 Flight Assist Override 会减弱自动航迹修正。Jagger 的惯性滑行由 [SpaceshipControls](src/main/java/dev/mcoo/aerobatics/integration/SpaceshipControls.java) 发出请求，FlyMe 决定是否保持世界速度。
- [Interceptor](https://www.nomanssky.com/interceptor-update/) 提到特定机型能在行星上悬停。水滴的设计把前进、升降、悬停和降落分开，沿革见[飞行开发日志](AEROBATICS-DEVLOG.md)，当前操作见[水滴航天器](README.md#水滴航天器)。

## 车辆动力学文献

### 开发时查阅

1. **Jonathan Y. Goh、Tushar Goel、J. Christian Gerdes（2018）**。[A Controller for Automated Drifting Along Complex Trajectories](https://ddl.stanford.edu/publications/conference-proceeding/controller-automated-drifting-along-complex-trajectories)，第 14 届国际先进车辆控制研讨会（AVEC）。[论文 PDF](https://ddl.stanford.edu/sites/g/files/sbiybj25996/files/media/file/marty_avec2018_fullpaper_0.pdf)

   车头朝向和行驶方向可以分别改变。MARTY 实车实验覆盖约 25–45 km/h，侧滑角绝对值最高约 40°。我们借鉴了区分速度方向和横摆角速度的方法。超过 90° 的掉头数据来自下文的 Minecraft 回放。

2. **Radu Serban、Michael Taylor、Dan Negrut、Alessandro Tasora（2019）**。[Chrono::Vehicle: template-based ground vehicle modelling and simulation](https://doi.org/10.1504/IJVP.2019.097096)，*International Journal of Vehicle Performance*，5(1)，18–39。[作者公开稿](https://projectchrono.org/assets/white_papers/chronoVehicle_IJVP.pdf)

   这篇论文介绍轮胎、悬架、动力传动及底盘如何分工。具体到低速滑移，另看 [Chrono 8.0 轮胎模型文档](https://api.projectchrono.org/8.0.0/wheeled_tire.html)的 Fiala tire model 一节。该实现用随时间演化的滑移状态改善接近零速时的表现，并耦合纵向和侧向滑移。

### 补充阅读

- **低速起步与横滑过零**　J. E. Bernard、C. L. Clover（1995），[Tire Modeling for Low-Speed and High-Speed Calculations](https://doi.org/10.4271/950311)，SAE 950311。纵向速度接近零时，以它作分母的滑移计算会变得敏感。文中讨论怎样把滑移率和侧偏角改为状态量。
- **带刹车转向**　R. Matthew Brach、Raymond M. Brach（2000），[Modeling Combined Braking and Steering Tire Forces](https://doi.org/10.4271/2000-01-0357)，SAE 2000-01-0357。解释制动力和转向侧力如何同时受到接地摩擦的限制。
- **轮胎曲线与组合滑移**　Hans B. Pacejka、Egbert Bakker（1992），[The Magic Formula Tyre Model](https://doi.org/10.1080/00423119208969994)，*Vehicle System Dynamics*，21，增刊 1，1–18。了解单方向滑移曲线如何用于组合工况。Jagger 本身没有拟合这套轮胎参数。

## 源码与引擎文档

### 可以直接对照的实现

这四个项目都在开发时查过。前三项链接指向当时检出的提交，VDrift 的函数链接是本次整理时补的。

| 项目与实现位置 | 值得对照的细节 |
| --- | --- |
| Kuruma（Minecraft） · [wheelContact](https://github.com/jdmmc/kuruma/blob/7a24f9105e2de6d62dfec5b7a9d40ff21d826b27/core/src/main/java/com/jdmmc/kurumamod/physics/CarPhysics.java#L1867-L1906) · [computeTireForces](https://github.com/jdmmc/kuruma/blob/7a24f9105e2de6d62dfec5b7a9d40ff21d826b27/core/src/main/java/com/jdmmc/kurumamod/physics/CarPhysics.java#L1788-L1823) | 先把车身平动和横摆换算到各轮位置，再按各轮转角投影。纵横向合力超过上限时，一起缩小两个分量。适合看横滑过零、带刹车转向和低速起步。 |
| Oversteer · [WheelSolver](https://github.com/AnshKaushal/oversteer/blob/7a5b33672332c6d2d4e0c4cbbb22b9bcffaf0d78/src/mainview/physics/vehicle/WheelSolver.ts#L319-L337) · [TireRelaxation](https://github.com/AnshKaushal/oversteer/blob/7a5b33672332c6d2d4e0c4cbbb22b9bcffaf0d78/src/mainview/physics/vehicle/components/TireRelaxation.ts#L20-L35) · [ShiftLogic](https://github.com/AnshKaushal/oversteer/blob/7a5b33672332c6d2d4e0c4cbbb22b9bcffaf0d78/src/mainview/physics/vehicle/components/ShiftLogic.ts#L100-L135) | 每个轮子单独记录接地处的形变。滑移逐步变化，衰减速度与滚动速度和松弛长度有关。自动挡另看滑移率、横向速度、延迟升挡和防熄火降挡。 |
| Godot Advanced Vehicle · [刷毛轮胎模型（Brush）](https://github.com/Dechode/Godot-Advanced-Vehicle/blob/84eaaec204a4f40b70d024752edacad055b869f4/scenes/vehicle/tire_models/brush_tire_model.gd#L8-L44) · [自动换挡](https://github.com/Dechode/Godot-Advanced-Vehicle/blob/84eaaec204a4f40b70d024752edacad055b869f4/scenes/vehicle/drivetrain.gd#L38-L64) | 一个函数从滑移、法向载荷与路面摩擦估算轮胎力，另一个比较相邻挡位扭矩、转速和换挡间隔。便于分清轮胎饱和与变速箱选挡。 |
| VDrift · [ApplyTCS / ApplyABS](https://github.com/VDrift/vdrift/blob/bc6d27931ec38acfc476c072802813b48c739d85/src/physics/cardynamics.cpp#L1080-L1135) · [UpdateTransmission](https://github.com/VDrift/vdrift/blob/bc6d27931ec38acfc476c072802813b48c739d85/src/physics/cardynamics.cpp#L1504-L1563) | 从单轮滑移追到牵引力控制和制动防抱死，再单独看换挡逻辑。Jagger 对应的入口是 [WheelFeedback](src/main/java/dev/mcoo/aerobatics/integration/WheelFeedback.java) 和 [RoadControl](src/main/java/dev/mcoo/aerobatics/control/RoadControl.java)。 |

开发时也看过 [BeamCraft](https://github.com/Local-UAE/beamcraft) 和 [EvecualMC](https://github.com/Lunar-Entertainment/EvecualMC)。前者将 BeamNG 与 Minecraft 连接，后者展示 Fabric 中的载具集成。二者在这里作为架构对照。

### 引擎与技术手册

- [Unity · Wheel collider friction](https://docs.unity.com/en-us/engine/6000.5/manual/physics-section/physics-overview/collision-section/collider-shapes/wheel-colliders/friction)　分别看轮胎沿滚动方向和侧向的摩擦曲线。曲线峰值和滑动段可以不同，越过峰值后仍可能有牵引力。
- [BeamNG · Pressure Wheels](https://documentation.beamng.com/modding/vehicle/sections/wheels/)　查 Stribeck 过渡和载荷敏感度。前者描述静摩擦如何过渡到滑动摩擦，后者描述轮胎载荷变化时有效摩擦系数怎样变化。
- [NSGo · vehicle3d](https://nsgo.dev/game/docs/vehicle3d/)　查 TireCurve 和逐轮冲量。摩擦圆和摩擦椭圆是限制纵横向合力的两种简化方法。
- [NVIDIA · PhysX 4，GTC 2019，第 32 页](https://developer.download.nvidia.com/video/gputechconf/gtc/2019/presentation/s9990-physx-4-raising-the-fidelity-and-performance-of-physics-simulation-in-games.pdf#page=32)　对照发动机、差速器、悬架、车轮和轮胎的职责。补充的 [PhysX 5.4.1 · Vehicles](https://nvidia-omniverse.github.io/PhysX/physx/5.4.1/docs/Vehicles.html) 另有低速约束说明，检索 `sticky tire` 可定位到纵横向速度都很小时的处理。

## FlyMe 对照

上游源码链接均指向 [FlyMe 37a1bee](https://github.com/McooServers/FlyMetotheMcoo/tree/37a1beeb75e15739cd3c10f099a95cc39ffdeabc)，相关 PR 可查阅最初的设计取舍。

### 从油门、制动和转向追到轮胎受力

1. [GroundProvider.sample](src/main/java/dev/mcoo/aerobatics/integration/GroundProvider.java) 读取沿车头方向的有符号速度，并用水平速度的两个分量计算速率。车头横过来时，前者可以接近零，后者仍然很大。单独按 S 减速时保留转向，独立脚刹不发送倒车油门。
2. [FlyMe 四轮遥测](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-api/src/main/java/dev/flymetothemcoo/api/GroundWheelTelemetry.java#L5-L18)按左前、右前、左后、右后排列。[WheelFeedback](src/main/java/dev/mcoo/aerobatics/integration/WheelFeedback.java) 只统计接地轮，按轴汇总驱动轮空转、制动滑移和抱死。单轮 `slipRatio` 表示纵向滑移，整车 `spinning` 表示服务端判定的惯性失控。
3. [RoadGripSimulation](src/main/java/dev/mcoo/aerobatics/control/RoadGripSimulation.java) 用速度、漂移角、横摆角速度和轴距的一半估计前后轴的侧滑需求，再结合轮帧分别平滑。Jagger 用 `rearSliding` 参与控制路径选择和自动降挡判断。这里的抓地余量是估计值，实际四轮受力由 FlyMe 计算。
4. 持续按 W 时，油门和 `requestDrift()` 是两路信号。FlyMe 报告失控且手刹已松开时，Jagger 暂停主动漂移请求，保留油门输入。在手刹保持松开的情况下，只有连续 8 次采样都没有漂移和失控标记、后轴不再判滑且侧滑角绝对值小于 10°，才会解除这项限制。
5. 在服务端依次看[驾驶意图和状态切换](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/GroundAxleDynamics.java#L109-L151)、[单轮滚动速度](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/WheelFeedback.java#L63-L116)、[按轴计算的侧向余量](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/AxleGrip.java#L19-L42)、[失控时的逐轮力矩](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/DriftDynamics.java#L52-L133)和[退出失控后的过渡](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/GroundAxleDynamics.java#L230-L282)。有四轮地面采样时，失控模型逐轮计算。单点采样走简化路径。相关改动见 [PR #12](https://github.com/McooServers/FlyMetotheMcoo/pull/12)、[PR #13](https://github.com/McooServers/FlyMetotheMcoo/pull/13)。

**历史对照**　两次都使用 Jagger 3.1.5 和野马 65，在混凝土路面持续给油并打满右舵，诱发失控后只松手刹。进入失控 0.4 秒后，FlyMe 26.76.150 测得横摆角速度 −23.5°/s，26.76.151 测得 +107.5°/s（右转为正）。这组试验关注车头有没有突然反向旋转，不能据此推断其他车包的漂移角度。详见[原始记录](https://github.com/RSEGordon/Mcoo-Like-Jagger/blob/1d77c0c611a079da734c6ad72c84d18e335106ac/TESTING.md#L100-L111)和[复测方法](https://github.com/RSEGordon/Mcoo-Like-Jagger/blob/1d77c0c611a079da734c6ad72c84d18e335106ac/tools/probe/FLYME-LAB.md#L33-L47)。

### 从姿态输入追到飞行轨迹

- **固定翼**　[早期提案 #14](https://github.com/McooServers/FlyMetotheMcoo/issues/14)讨论压坡时的升力方向。可对照 [FixedWingAeroModel](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/FixedWingAeroModel.java#L149-L212) 中有符号迎角、侧滑角、失速和升力方向的计算。补充阅读 [NASA Glenn · Banking Turns](https://www1.grc.nasa.gov/beginners-guide-to-aeronautics/banking-turns/)。
- **直升机**　对照 [AirPhysicsSolver 的旋翼机控制](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/AirPhysicsSolver.java#L1193-L1243) 与 Jagger 的 [HeliPilot](src/main/java/dev/mcoo/aerobatics/control/HeliPilot.java)，把玩家松杆、回平和主动悬停分开观察。
- **航天器**　[PR #15](https://github.com/McooServers/FlyMetotheMcoo/pull/15) 与 [shipCoast 分支](https://github.com/McooServers/FlyMetotheMcoo/blob/37a1beeb75e15739cd3c10f099a95cc39ffdeabc/flymetothemcoo-core/src/main/java/dev/flymetothemcoo/core/physics/AirPhysicsSolver.java#L941-L962)说明无推进、升降或平移输入时，为什么船头能转、飞船还能沿原方向滑行。

## 复测入口

开发基线为 Minecraft Java 26.2、Java 25、Fabric Loader ≥ 0.19.3、Fabric API ≥ 0.159.0。3.1.13 发布前的隔离试车使用 FlyMe 26.80.155 和 HiOre 26.70.98。复测时记录两端实际版本、车包、驱动布局、辅助开关和路面。不同版本的依赖要求见[安装说明](README.md#安装与首次使用)。

按[开发与测试](README.md#开发与测试)准备好本地依赖后，在仓库根目录执行以下命令。第一条检查整包及控制逻辑，第二条可用于单独复查前后轴状态估计。

```powershell
.\gradlew.bat check --offline --warning-mode fail
.\gradlew.bat roadGripTest --offline
```

- **刹车转向**　分别试先转向再按 S、按住 S 再转向、同时按下。观察前轮是否抱死、车头角度和移动轨迹。自动场景 `brake_turn_s`、`brake_turn_s_entry` 覆盖第一和第三种顺序。
- **持续给油**　在独立单人世界里按住 W 并转向。车尾滑出、车身转过来后继续给油，记录前后轮滑移、横摆角速度、水平速率、车头投影速度及模拟挡位。用 `spin_power` 对照短拉手刹的 `spin_lock`，另用 `spin_brake`、`road_pad`、`wheel_assists` 检查制动和辅助。纯动力组不一定触发失控。
- **数据判读**　按轮帧 `physicsTick` 去重，缺帧标成未知。它与 `GroundVehicleStatus.serverTick` 使用不同的时间基准，不能直接相减。场景细节见[隔离实验说明](tools/probe/FLYME-LAB.md)、[GripReplay](tools/probe/java/lab/GripReplay.java)和[测试记录](TESTING.md)。

[Controlify](https://github.com/isXander/Controlify) 用于可选手柄接入，[FlightAssistant Continued](https://github.com/Henner4746/FlightAssistant) 用于可选飞行仪表联动。组件和图标的来源及许可见 [NOTICE](NOTICE)。

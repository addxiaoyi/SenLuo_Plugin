# 森罗全系列开发交接

2026-11-20。目标平台为 Minecraft 1.21.11、Paper 132／Folia 14、CraftEngine 26.9.1。运行服用 Java 21，构建根工程同时准备 JDK 21 和 JDK 25。

合并保留了前一交付批次的厨房服务端实现：带料蒸笼、便当袋、八仙桌、长凳、悬挂串、稻草人与垃圾桶的状态、恢复、回收和资源检查。相关客户端、跨区／卸载、保护和完整真人流程仍按对应检查点保持 OPEN。

## 2026-12-08 Deco 果篮状态模型

`import_sources.py` 新增 `BASKET_STATE` 与 `BASKET_FRUIT`。index 匹配 `basket_(apple|chorus|egg|glow_berries|sweet_berries)_([123])` 时，导入工具把 custom_model_data 设为 `strings=[水果]`、`floats=[数量]`（chorus 写作 `chorus_fruit`），并交给 `selected_model` 选模型。

生成的 `kdeco_kaleidoscope_cookery_plus/items/basket.json`：按 custom_model_data 的 strings[0] 选水果，floats[0] 选数量，兜底为 `basket/empty`。

- apple：1／2／3 对应 `basket/apple/1`、`3`、`5`。
- chorus_fruit、egg、glow_berries、sweet_berries：1／2／3 对应 `2`、`4`、`6`。

pack-validation 的 reachable_custom_models 从 2747 增至 2762。验证：`import_sources.py --check` 与 `./gradlew -p series :deco:compileJava` 通过。果篮外观需要进服确认，为 OPEN。原有 OPEN 项保持原样。

## 2026-12-08 酒馆饮用恰逢重载（方案 1）

用户确定采用方案 1。`Drinks.validateDrink` 在识别为酒馆饮品后调用 `tryEnterResources()`；读门关闭时取消 `PlayerItemConsumeEvent`，饮品留在玩家手中，并发送与 `BottleController` 一致的提示“资源正在重载，请稍后再试。”。读门开启时沿用原有的效果读取与 `Drinks.drink` 施加流程。

验证：`./gradlew -p series :common:compileJava :tavern:compileJava` 通过。Paper／Folia 实服重载期间的饮用流程验证仍为 OPEN，其余 OPEN 项保持原样。

## 2026-12-08 Deco 面包片、垃圾桶与茶壶模型循环

Deco 导入报告的 pending 从 126 条降到 124 条，本批移出 2 条：`bread/trans/take_slice` 和 `cookery_plus/trans/rubbish_bin/dispose`。

- 面包片：源战利品表 `kaleidoscope:bread/bread_slice` 每次抽 1 份，`take_slice` 执行 8 次，所以转成“切换状态＋发放 8 个 `kaleidoscope_deco:kaleidoscope_bread/slice`（沿用 `gives`）＋`entity.item_frame.remove_item`”。`import_sources.py` 新增面包片物品定义：1 秒食用时间，饱食 1，饱和 2。item_definitions 因此从 1340 增至 1341，pack-validation 的 items 与 reachable_custom_models 各加 1。
- 垃圾桶：`DecoRule` 新增 `dispose` 字段（值为 3）。`DecoController.dispose()` 把主手物品放到列表最前面，列表保留最近 3 组，随后清空主手，音效为 `block.copper_trapdoor.close` 与 `block.lava.extinguish`。列表通过 `SavedItems` 存入 `kaleidoscope_deco:bin_v1`，加载时按序号读回。
- 茶壶：上一批留待后续的 `floats[0]` 0–4 循环已完成。ticker 每 tick 把循环值写进家具来源物品的 custom_model_data，再调用 `refreshElements()` 刷新展示。

验证：`./gradlew -p series :common:compileJava :deco:compileJava` 通过。实机效果（面包片发放、垃圾桶存档恢复、茶壶模型变化）仍 OPEN。工作区里 `tavern/Drinks.java` 的 8 行改动属于本批范围以外，保持原样，暂存时排除。

剩余：交互、组件和谓词 52 条，overlay 72 条。原有 OPEN 项保持原样。

## 2026-12-08 Deco 持续运行组（茶壶、龙头、面包机计时）

Deco 导入报告的 pending 从 131 条降到 126 条，本批移出 5 条：`bar/trans/tap/open`、`tap/close`、`cookery_plus/trans/teapot/boil`、`teapot/calm`、`bread/trans/start`。

- 导入工具：`TICK_FUNCTIONS` 把开启类函数转成“音效＋`tick` 数据”，关闭类函数只转成音效。`tick` 数据来自源 `tap/tick`、`teapot/tick`、`bread/process/machine_timer` 和 `finish`，内容包括粒子、3% 概率、偏移、计时节点音效、155 tick 时长和完成状态 `machine_finish`。
- Java：`DecoRule` 新增 `Tick`／`Cue` 记录。`DecoController.refreshTicker()` 在交互后和 `onLoad` 时，按当前状态在家具所属 region 调度器上启动每 tick 任务，任务在 `tryEnterResources()` 读门内执行。龙头和茶壶在 20 格内有玩家时运行；面包机计时到点后切换到 `machine_finish`。状态改变或家具失效时，任务自行结束。
- 茶壶 `floats[0]` 的 0–4 循环已经写进数据（`cycle`），展示实体的模型数值同步留到后续批次实现。

剩余：交互、组件和谓词 54 条，overlay 72 条。原有 OPEN 项保持原样。

## 2026-12-08 Deco 面包机放入与取出

Deco 导入报告的 pending 从 133 条降到 131 条，本批移出面包机 2 条。`bread/trans/put_bread` 转成"切换状态＋扣 1 个面包（`consume`）＋`entity.item_frame.add_item`"。`bread/trans/take_bread` 由 Shift 右键触发，转成"切换状态＋发放 1 个面包（`gives`）＋`entity.item_frame.remove_item`"。Java 端直接复用已有的 `consume` 和 `gives` 流程，本批没有改动 Java 文件。

以下条目留到后续批次：

- `rubbish_bin/reclaim`、`scarecrow`：会授予成就，归入成就授予 OPEN 项。
- `teapot/boil`／`calm`、`tap/open`／`close`、`bread/start`：会添加 tick 标签，需要持续运行的逻辑。
- `bread/take_slice`：使用自定义战利品表 `kaleidoscope:bread/bread_slice`。
- `rubbish_bin/dispose`：需要保存物品栈列表。
- `leave_me_alone_box/open`：依赖 `sh:` 动画库。

剩余：交互、组件和谓词 59 条，overlay 72 条。

## 2026-12-08 Deco 果篮与果盆移植

Deco 导入报告的 pending 从 143 条降到 133 条，本批移出 10 条：果篮的苹果、紫颂果、发光浆果、甜浆果放入 4 条，五种水果取出 5 条，果盆 `fruit_basin/add_item` 1 条。`deco_interactions.py` 的转换规则如下：

- 放入：转成"切换到下一状态＋扣 1 个物品（沿用 `consume`）＋放入音效"。
- 取出：转成"切换到上一状态＋发放 1 个水果（新增 `gives` 字段）＋拾取音效"。

`DecoRule` 增加 `gives` 字段。`DecoController` 在状态切换提交后，通过 `onPlayer` 在玩家所属 region 线程、`tryEnterResources()` 读门内发放物品；非创造模式才发放，背包装满时掉落在玩家脚下。

`basket/add_egg` 数量达到 3 时会授予 `kaleidoscope:cookery_plus/basket` 成就，所以它继续留在 pending，跟下方的成就授予 OPEN 项一起等用户决定。

剩余：交互、组件和谓词 61 条，overlay 72 条。

## 2026-12-08 Deco 食用效果组移植

Deco 导入报告 pending 从 179 条降到 143 条，本批移出食用效果 36 条。`series/tools/deco_interactions.py` 新增 `meal_effects` 解析器，把 `kaleidoscope_meals:effect/eat/*` 函数里的音效（含坐标写法的音量）、药水效果、`random_chance` 概率和成就命令转成结构化 `eat` 数据，并写入 catalog.json。`DecoRule` 增加 `Eat`／`Sound`／`Effect`／`Advancement` 记录，旧的 8 参数构造器继续保留。家具状态变化仍走 `DecoController` 原有的 region 线程流程。音效和药水效果通过 `onPlayer` 在玩家所属 region 线程执行，全程持有 `tryEnterResources()` 读门。

以下三项保持 OPEN，等用户决定：

- 成就授予：catalog 已保存解析好的成就数据，Java 端暂时跳过授予。可选 A 导出 `kaleidoscope:cookery/*` 成就定义后授予，或 B 留到后续批次。
- pearl_meal 传送：pearl_meal、chorus_eggs、chrous_platter 三条都调用 `pearl_meal/tp`（4 格范围 `spreadplayers`），所以继续留在 pending。实现时改用 `teleportAsync`。
- slime_ball_meal：使用 200 tick 计分板计时，到时执行 `effects/slime_ball_meal`，继续留在 pending。

剩余：交互、组件和谓词 71 条，overlay 72 条。导入命令使用仓库 `.venv` 的 Python（需要 nbtlib）。

## 2026-12-08 酒馆资源读门接入

系列 common 新增 `SeriesResourceGate`，基于 CraftEngine `resourceOperations()` 共享一份读取 lease，状态机与 Cookery `CeResourceReadGate` 一致（提交 9845b48）。`SeriesPlugin` 启用后发布首个代际，停用时先调用 `invalidate()`；`SeriesResourceReloadListener` 在 CE 重载时先关闭准入，再在全局调度器上等待 `isReloading()` 结束后重新发布，超过 30 秒记录 severe 日志。各模块通过 `tryEnterResources()` 取得 guard。

酒馆接入三处，读写 CE 状态都在 guard 内完成，原有 region 归属检查保持原样：

1. **龙头装瓶**：`TapController.tick` 计时结束后取得 guard，再进入 `extract`，权限检查、酒桶与瓶子控制器查询、装瓶和炼药锅写入都在其中执行；读门关闭时本次装瓶结束，玩家重新触发龙头即可。
2. **瓶子取酒**：`BottleController.interact` 取得 guard 后进入 `serve`，领取成品与雪克杯倒酒都在其中执行；读门关闭时提示玩家稍后再试，物品保持原样。
3. **饮用效果**：`Drinks.drink` 的延迟任务在确认事件有效后取得 guard，再施加效果。

README 核对：第 71 行特调效果说明（同类时长相加后乘 1.2，等级与概率取最大值）与 `DrinkEffect.mix` 一致；第 68–69 行雪克杯时长分段与领取规则同样一致，本批保持原文。

验证：`./gradlew -p series :common:compileJava :tavern:compileJava` 通过。Paper／Folia 实服重载期间的龙头、取酒与饮用流程验证 OPEN；饮用恰逢重载那一 tick 的处理已采用方案 1（见顶部“酒馆饮用恰逢重载”一节）。

## 2026-12-08 抽奖机三段动画

抽奖机投币后按保存的剩余 ticks 分三段播放动画，实现集中在新增的 `series/doll/src/main/java/net/kaleidoscope/doll/LotteryAnimation.java`（提交 cd008c1）：**60→46 投币**，代币边缩小边下沉进投币口，伴随蜡粒子；**45→11 转动**，机身绕 Y 轴旋转并轻微摇晃，每 5 tick 播放一次按钮声；**10→1 出奖**，对应档位的礼盒从出货口升起，伴随绿色粒子。ticks 到 0 时沿用现有掉落逻辑发奖，同时清除动画显示。

动画在抽奖机所属 region 的 ticker 里驱动。阶段完全由保存的 ticks 推算，家具加载或放置时如有待完成的抽奖就接着播放，所以服务器重启后可以从原阶段继续。存档结构保持原样。`GiftBoxes.BOXES` 改为包内可见，供动画读取礼盒物品；投币音效改为紫水晶芽放置声。

验证：`./gradlew -p series :doll:compileJava` 通过（common、doll）。实机验证（动画位置、缩放、节奏）仍 OPEN。

## 2026-11-21 作物支撑检查（融合版）

支撑检查统一经由 `SourceCropSupportChecks` 有界 region 队列派发：放置、形状更新和资源忙时的原生 tick 都写入该队列（上限 2,048 项，全服每 tick 派发与处理各 16 项）。每项在目标所属 region 线程重新确认归属与已加载状态、取得 CE 资源读门，并通过 `supportBehavior` 识别当前代际行为后，才执行原生支撑／破坏逻辑。`SourceCropSupportRecovery` 在作物代际发布后和区块加载时扫描已加载自定义区块，把发现的作物位置写入同一队列；队列满时回到原生排程。

骨粉从目标判定到 `performBonemeal` 返回由同一 guard 连续持有；执行时在所属 region 重新读取当前方块，校验定义与行为代际后才写入成长。原版 `ItemStack.useOn` 后续的施肥事件、扣粉和创造模式恢复仍在回调之外，完整骨粉物品事务保持 OPEN。

历史数字：main 侧根 Python 329/329、系列 78/78；codex 侧 Java 992/992、根 Python 340/340、系列 78/78、connected Node 279/279。融合版的 Java 构建与回归以本次合并提交后的验证为准。村庄冷启动工具新增离线装配流程（staging 构建后发布，失败时清理半成品并可重试），属于离线证据。Paper/Folia 实际重载、支撑丢失、唯一掉落、CE 空 delegate 期间的回调、自然生成屏障、玩家／客户端流程与 Folia watchdog 根因仍 OPEN；C14 为 `unit_tested`，全系列 `accepted=[]`。详见[恢复机制和验证范围](research/cookery-support-recovery-2026-11-21.md)。

## 2026-11-21 种植和镰刀资源保护

三种源作物的种子从 CraftEngine 构造放置上下文前开始持有资源读门，直到原有放置、保护事件和扣种逻辑返回。范围镰刀整次同步挥砍共用读门，覆盖方块分类、事件、收割和耐久结算。旧包即使没有安装这三种作物也能发布资源代际供镰刀使用。要启用种植保护，部署新插件时应同时替换以旧 `block_item` 配置生成的厨房包。

根工程 `test shadowJar acceptanceJar` 通过，Java **1055/1055**，无失败、错误或跳过；根 Python **329/329**。重导出的 `build/distribution/kitchen-crops-guarded.zip` 通过 ZIP CRC 及三种种子配置核对，仍包含 **612/612** 条来源配方，SHA-256 为 `93fd4d3d307d62a7b4847d832152d2a792ee93f216556a38036d033c294de0d3`。

骨粉连续 guard 与支撑意图重放的融合说明见本文件“2026-11-21 作物支撑检查（融合版）”及[读门覆盖范围](research/cookery-resource-read-gate-2026-11-20.md)。Paper、Folia 和客户端仍待实测。

## 2026-11-21 源作物资源读门接入

番茄、辣椒、生菜的随机生长和 Cookery 采收回调现已使用同一 CraftEngine 资源协调器。启动与重载后在独占 lease 内核对三种作物的定义和各龄状态身份、重绑形状并发布代际；读门不可用时跳过回调，随机生长写入前再次核对目标的当前状态。相关回归检查 CE 写入者互斥、状态变动后的准入拒绝及失败时释放 lease。

本批根工程 `test shadowJar acceptanceJar` 通过，Java **976/976**，失败、错误、跳过均为 0；根 Python **329/329**，系列 Python **78/78**。未运行 Paper、Folia 或客户端。骨粉完整事务、种植、支撑丢失、范围镰刀在进入回调前的读取，以及原生生成和绕过 CE 协调器的写入仍未纳入屏障。详见[读门覆盖范围](research/cookery-resource-read-gate-2026-11-20.md)。

## 2026-11-21 村庄发布验收运行器与来源审查

共享系列运行器已增加独立村庄发布验收模式：从已冻结候选和精确启动记录启动，不接受 Java／位置参数覆盖；复核工作流前后资源包、冷启动注册／回滚收据、食物与附魔 smoke、正常停服及所有冻结输入，并保留原始控制台和收据。离线回归还覆盖损坏候选的受控失败及实例／结果路径隔离。固定 `cache/mojang_1.21.11.jar` 若存在会绑定摘要；其他 cache 不扩张冻结范围。收据语义检查和证据保存复用同一份有界、身份稳定的原始字节快照。

本批完整专项 Python 为 **70/70**（候选、收据报告、启动记录、共享运行器），伪进程测试不启动 Java 或 Minecraft；两套全量 discovery 也通过，`tools` **329/329**、`series/tools` **78/78**，共 **407/407**。准确的 CraftEngine helper 1.0.234 第一方仓库／提交／tree、408 个 mojmap class 与固定 CE JAR 的逐字节比对，以及 InjectedCustomChunkGenerator 直接读取特征的调用链已登记到[来源审查](research/craftengine-resource-barrier-source-2026-11-20.md)和 JSON 证据；这是静态来源对应，不是可复现构建证明。

当前配方权威状态以 `docs/research/series-runtime-2026-11-18.json` 为准：**612/612 已导入，pending=0**；导出段为 teapot 11、accurate foods 94、chopping 16、bamboo tray 28、stockpot 105、pot 225、普通 recipes 142。交接中出现的 `550/612`、`62 pending`、`558/612` 和 `54 pending` 都是保留的历史检查点，不能作为当前缺口。当前剩余是逐条玩家合成／原料链、菜单／外部依赖和客户端／实服验收，不应通过重跑旧 importer 覆盖现有交付。

## 2026-11-21 高汤锅编辑与葡萄随机刻

高汤锅配方编辑现支持独立的新建、编辑和删除入口，并保留旧精准与余弦配方的新建选项。导入配方按完整严格 schema 写回原来源文件，文件外部变化时拒绝覆盖；成功后更新来源索引和运行注册表。颜色、物品 ID、原料槽、数量、时间与汤底输入均有校验反馈。根工程全量 Java **972/972**、0 失败／错误／跳过；新增高汤锅相关定向回归 18/18。根 Python `tools` 329/329（本地进程以 `GIT_CONFIG_COUNT=0` 清除损坏的继承 Git 配置），`series/tools` 78/78。根工程 `compileJava`、全部 NMS 变体编译和 `shadowJar` 通过。

Tavern 葡萄从 68 tick 脉冲改为每个服务端 tick 按 `randomTickSpeed` 独立抽样，继续只在每次尝试时最多推进一级。规则回归 4/4 通过，系列 Python 78/78 通过。Paper/Folia 实服和客户端窗口按用户安排延后；本条单元与构建证据不升级自然葡萄藤架、村庄生成或客户端验收状态。

本轮只读审计确认，`VillageLootBridge` 已由生产插件 `onEnable` 注册，但源村庄 loot table 和自然结构生成仍未接入，因而不能据 listener 注册认定村庄战利品已在实服工作。修正的失败恢复爆炸监听现在只检查当前线程拥有且已加载的方块；非本区方块不读取，也不从原生爆炸列表移除。回归覆盖该边界，但真实 Folia 跨区爆炸事件仍待验证。源作物重载后的龄形状会在 CE reload 完成并取得资源 lease 后重绑；随后接入的资源读门及其覆盖范围见上方记录。

真实服务器窗口按用户安排延后。本批没有真实候选、Paper／Folia 冷启动或客户端验收。生产激活、所有 native reader／writer 的统一资源屏障、首次 `loadLevel` 前拒绝失败、自然五 biome 生成、完整玩家／客户端流程，以及 Folia watchdog 根因仍 OPEN；本运行器不能替代这些验收。C14 仍为 `unit_tested`，全系列 `accepted=[]`，总目标继续进行。

## 2026-11-20 原生结构 codec 与精确启动记录

新增休眠的 `VillageStructureCodec`，仅由独立验收探针在真实冷启动窗口、完整原生预检通过且五模板临时发布时调用。未来运行必须完成 5 biome × 4 rotation 的 20 组实际具名元素／结构片保存恢复，以及 41 个来源 CE 方块位置 × 3 mirror × 4 rotation 的 492 组完整属性检查，随后仍由本次独有 sentinel 触发生产事务完整回滚。固定位置、ground delta 0、空 junctions；不放置世界，不预热查询 cache，不把原生 processor 输出、邻区生成或服务器重启算入这些数字。当前只通过编译与真实 ABI／调用边界检查，**真实 20／492 仍 NOT_RUN**。严格离线报告检查器从仓库内固定 NBT 独立导出完整位置／属性及旋转边界，拒绝缺失、重复、错位、摘要复用和伪整数；合成 fixture 不是原生运行证据。见[探针及覆盖边界](research/cookery-village-publication-smoke-2026-11-20.md)。

新增只准备／复核的独立启动记录，绑定完整候选 SHA、直接 Java、固定 argv／cwd／允许环境；沿用原验收 `Xms512M/Xmx2200M`，不启动进程。审查补齐准备时间不得早于候选、PATH 组件分隔符与 System32 链接验证，以及 POSIX profile 大小写边界；未知秘密值不读取或输出。探针 manifest 显式声明 Mojang namespace，固定两平台 remapper 静态分支核查支持跳过 Spigot remap；实际 defining JAR 仍须未来收据匹配。见[冻结与启动记录命令](research/cookery-village-candidate-freeze-2026-11-20.md)。

最终根 `test shadowJar acceptanceJar` 通过 **966 项 Java、103 套件，0 失败／错误／跳过**；根 Python 全量 **310/310**，最后三处启动工具补强另复跑 **13/13**。结构报告与候选专项 **38/38**。完整 XML、两轮成功 Java 日志、Python 日志、来源和产物冻结在 `build/evidence/village-codec-launch-final-1/`。生产 JAR SHA-256 为 `7123b95728c67129fdc0a2d121060f8e94c4f0deb1d5b17264545762baab3249`，探针为 `24710eb57c5e91e4537dfeac7b28790d628d6c9ba323e28f8821cda18ced20c2`；厨房及村庄包仍分别为 `32ac83dcb54301ccf3e017e9a4a41f36292f4a2a94df9ab17915ca43a19e6bfe`／`660e567a894617b318562205b8445058c07ebd055a322014e6da1bc9e7042174`。完整身份见[本批验证](research/cookery-village-codec-launch-validation-2026-11-20.json)。

精确 Paper／Folia 提交与 49 个去重 feature patch 核查补齐调度来源：生成和加载都到共同 `join322`，而 `createTask/setGenerationTask` 已在 `schedule/run` 前取得任务及邻区使用权。完整屏障需要更早的非等待准入、取消／卸载／恢复协议和服务器首次 `loadLevel` 前的失败响应，尚未实现。实服窗口按用户安排延后，本批未启动服务器、未准备真实候选；生产自然接线、完整 reader／writer 屏障、五 biome 持久化、全部玩家／客户端验收与 watchdog 根因仍 OPEN。C14 保持 `unit_tested`，全系列 `accepted=[]`，总目标继续进行。

## 2026-11-20 村庄候选输入冻结与 CE 准确源码核查

新增只读候选冻结／启动前检查／收据关联工具，拒绝既有世界、已有结果、未显式启用的初始村庄数据包，以及未声明的活动插件。它逐文件比较厨房 ZIP 与真实安装目录，检查村庄空 processor／生产 JAR 清单一致，冻结四份 defining JAR、三份 source plugin、全部初始 datapacks、已知配置／资源／依赖及 Java bin／lib／conf／release 文件；重新枚举集合以拒绝删空角色、缺失运行时清单、新增依赖和路径别名。初始可变 CE 数据与状态分配 cache 另存散列，启动前须匹配，运行后不冒充不可变输入证明。工具不启动进程、接受 EULA、改配置／堆／watchdog，当前没有真实已准备候选。

本批全量根 Python **292/292** 通过，最后规范路径别名补强另复跑 **18 项**候选测试通过；报告检查原 15 项也通过。Java／生产资源未改，本地不重复 JVM，沿用上一批 963 项证据；生产／probe／两包哈希仍为下批身份。使用真实当前 ZIP 的静态安装复核检查了 **2,399 个厨房文件**及生产／村庄清单原始字节，全部通过；首份长 Windows 路径提取失败保留，加入扩展路径读写和真实长路径回归后在新目录复核成功。合成临时目录、真实静态包检查均不算服务器运行。工具及边界见[候选冻结说明](research/cookery-village-candidate-freeze-2026-11-20.md)，身份与失败记录见[本批验证](research/cookery-village-candidate-validation-2026-11-20.json)。

官方 Maven CE 26.9.1 源码与公开提交 `2b9e6f59a0bf4dac7f71958c0ea96c14b8e44985` 核对 2,033 个 Java 文件，2,032 个 Git blob 在仅规范化换行后精确匹配；唯一 PREMIUM 标志发布变体单独验证保留。相近 26.9 tag 不够准确。当时固定字节码已证明 Moonrise 加载分支会在 `ChunkStep.apply` future 未完成时执行 join；后续精确源码／分支核查补足生成也到共同 join，并补齐服务器调度来源，详见上批新记录及[源码身份和具体边界](research/craftengine-resource-barrier-source-2026-11-20.md)。CE 原生 helper 来源及完整协作实现仍缺，没有升级依赖或生成冒充完整屏障的局部补丁。

实服窗口仍按用户安排延后；下一候选还须独立准备并固定 remap defining 产物、启动命令／环境、初始 CE 可变状态及整轮退出／工作流证据。生产激活、启动失败响应、完整 reader／writer 屏障、自然五 biome／持久化、全部玩家／客户端验收和 watchdog 根因继续 OPEN，总目标未完成。

## 2026-11-20 真实冷启动发布／回滚验收入口

独立验收 JAR 新增默认关闭的 `village-publication-smoke`，从 onLoad 注册 CE 初始后置回调，在真实冷启动窗口迁移／准备五模板并调用生产发布器。最终只读观察主动抛出本次独有异常，必须由同一生产事务完成完整回滚；核对 21 槽位、全部模板 cache、原生世界仍为空、窗口内排斥写入及关闭后可重新申请真实 lease。初始 maxSize 已为 MIN_VALUE 的槽位按 no-op 记录，不为凑数篡改缓存。生产插件仍无启动调用，未启用自然生成。

生产事务补充调用方最终只读验证及回滚后的原始深度一致性验证；字段身份恢复但内容／CE 世代或验证失败仍为 `INDETERMINATE`。探针绑定并复核生产、探针、CE、原生服务器四份 defining JAR；UUID 注册与最终收据以强制写入的新临时文件和原子硬链接公布，拒绝覆盖，缺回调／重复回调另记失败。只读 Python 检查器核对独立冻结清单、注册阶段、完整来源、类型化身份、列表校验和、权重展开、完整 cache 及所有恢复状态；初稿六种矛盾／伪造记录被错误接收的问题已复现、保留并补回归拒绝。

组合根 `test shadowJar acceptanceJar` 通过 **963 项 Java、102 套件，0 失败／错误／跳过**；根 Python **274/274**，新增报告合同 15 项使用合成夹具，不算运行收据。首轮全量 Python 因继承的空值临时 Git 配置在子进程中被拒绝，169 项执行、8 个 fixture 错误仍记 FAIL；仅在本次只读测试进程设 `GIT_CONFIG_COUNT=0` 后全量复跑通过，没有修改仓库／全局 Git 配置。Java 首轮通过。生产 JAR 为 `258dfd37c65126781493238fda02f71a0b39a2e0f9a5725290d1b16e11ae4f1d`，新探针为 `819ae2d0e9f47de7fb939a4154417b4d3e3ef163c68908398e7ec9d8536d2fb3`；两包哈希仍沿用下批。冻结证据位于 `build/evidence/village-publication-smoke-final-1/`，见[入口及配置](research/cookery-village-publication-smoke-2026-11-20.md)和[验证身份与限制](research/cookery-village-publication-smoke-validation-2026-11-20.json)。

固定 Paper/Folia 字节码另证明 Bukkit.shutdown／native halt 不能保证在 STARTUP 回调返回后阻止首次 loadLevel，CE 和普通插件生命周期还会捕获 Throwable。因此未用抛错或 shutdown 冒充启动失败屏障；未知部分恢复仍缺安全阻止世界载入的边界。探针本身不认证完整 CE 配置／资源包，正式候选须另行冻结这些输入及整轮日志／退出／工作流。用户尚未安排实服窗口，本批探针仍 **NOT_RUN**；生产接线、完整资源屏障、自然生成／持久化、全部玩家／客户端验收和 watchdog 根因继续 OPEN，总目标未完成。

## 2026-11-20 村庄一致发布与冷启动窗口前置

新增有界一次性发布事务及窄 R7 适配器，统一处理五模板 cache、原 processor list 与五个原 pool 的 raw／expanded／maxSize 共 21 个槽位。保留 registered 对象、holder、fallback 和第三方条目身份，不重新绑定 registry。候选重新与完整固定来源迁移及当前有效池比较，包含全部状态／NBT、实体／PDC、作者、合法查询 cache、厨房语义和 CE 世代。事务覆盖每个槽位写入前／后的失败切点，逆序恢复包含抛错槽位；未知外部值不覆盖，恢复异常及失去排他窗口明确报告 `INDETERMINATE`，不计成功。

独立静态核查确认固定 Paper/Folia 初始 STARTUP 在世界载入前同步运行 CE 后置任务，原生 registry／StructureTemplateManager 已存在。新冷启动窗口使用实际服务器线程、全局根身份、空原生／Bukkit 世界、CE 初始化／配置／FEATURE 条件、真实私有 lease、固定类资源摘要与精确调用点。拒绝把 `isSameThread`、global scheduler 或布尔就绪当作屏障；只允许原线程关闭自己的 lease。该实现尚无生产调用者，目标服务器实际窗口及 private-final 写入仍 **NOT_RUN**。另核实 CE 任务会吞掉 Throwable，未来入口必须有真实启动失败响应，不能仅靠回调抛错后继续载入世界。

根 `test shadowJar acceptanceJar` 首轮通过 **953 项 Java、101 套件，0 失败／错误／跳过**；其中新增发布事务 63 项、冷启动 ownership 6 项、原生产物／实际 StackWalker 检查 7 项。Python 源码本批没有改变，沿用上一批 259/259 的结果，不虚记重跑。生产 JAR SHA-256 为 `11c68822b302b4871eae4729b7b8397f6fb5bba93528f5a55f9ace5a54f163f5`，探针与两个包仍为下批记录的原哈希。冻结证据位于本地 `build/evidence/village-publication-final-1/`，见[发布实现与边界](research/cookery-village-publication-2026-11-20.md)及[本批验证身份](research/cookery-village-publication-validation-2026-11-20.json)。

本批没有注册启动任务、发布自然池或启动实服。前置数据包发现／安装、启动失败响应、实际激活、CE／原生 reload 和 disable 的完整 reader／writer 屏障、五 biome 自然选择、结构片与 CE/controller 持久化，以及全部玩家／客户端验收仍须继续完成。实服窗口按用户安排延后，总目标保持进行中。

## 2026-11-20 镰刀取消、共享读取门与有效村庄池前置

修正普通植被破坏的剪刀损耗归属：实际 `ShearsItem.mineBlock` 不调用 `Item.mineBlock`，且零硬度非 FIRE 植物仍可磨损。现在按实际声明类及完整签名捕获两种已核实实现，保留原工具完整组件、数量、槽位、真实损耗／断裂事件认证。原生破坏被取消且完整观察无归属损耗时，外部监听器切槽不再误记为本操作已提交并扣镰刀耐久；观察失效、归属判断异常、真实损耗／断裂及原生异常仍保留 PARTIAL／失败。见[镰刀实现与边界](research/cookery-source-sickle-2026-11-20.md)。

新增独立 CE 共享读取门，覆盖真实 lease、跨线程最后释放和加入读者验证竞态；尚未接入作物回调。五类原生有效池／processor 仅构造未发布候选，保持第三方对象、顺序、权重及 fallback，并拒绝 raw／expanded 分歧、语义冲突和超界分配。村庄包新增稳定命名的空 processor，占位必须在原生注册表读取前预装启用；没有自动安装或自然厨房接入。完整骨粉公开入口仍缺失，不从 PlayerInteract 回调提前执行原生物品事务。见[共享门及入口核查](research/cookery-resource-read-gate-2026-11-20.md)和[池准备及占位要求](research/cookery-village-pool-preparation-2026-11-20.md)。

组合根 `test shadowJar acceptanceJar` 通过 **877 项 Java、97 套件，0 失败／错误／跳过**；根 Python **259/259**。独立村庄分支先通过 667 项 Java；组合结果才覆盖当前完整来源。Mockito 改用其支持的 premain agent。首轮 864 项中的一项新增字节码断言失败已修正；下一轮测试 JVM 原生分配 2,577,008 字节失败，完整崩溃、replay、XML 和 JAR 均保留，不计通过。最终仅限制本地测试即时编译开销后全量重跑通过，没有改变服务器堆、watchdog、其他项目进程或测试断言。

生产 JAR SHA-256 为 `b65e3b412e2c7b186123eae179cfb4a3f0a447694b146409e6bc397722d52516`；探针仍为 `1edd0d2dae7fa867beb9285ac32bf0c0b22f9508054f09b2f349cd8dd88f0f35`，厨房包仍为 `32ac83dcb54301ccf3e017e9a4a41f36292f4a2a94df9ab17915ca43a19e6bfe`。新村庄占位包为 `660e567a894617b318562205b8445058c07ebd055a322014e6da1bc9e7042174`。冻结产物、日志和 XML 位于本地 `build/evidence/resource-gate-sickle-village-final-5/`；完整身份与检查范围见[本批验证记录](research/cookery-resource-sickle-village-validation-2026-11-20.json)。

用户选择先继续代码完善、实服窗口稍后安排，本批 Paper/Folia／客户端验收仍 **NOT_RUN**。一致发布／回滚、真实无生成读者生命周期、CE／数据包 reload 屏障、五 biome 自然选择与持久化、完整原生作物入口及 watchdog 根因继续 OPEN；C14 保持 `unit_tested`，全系列 `accepted=[]`，总目标未完成。

## 2026-11-20 来源镰刀原生分类与工具属性

`c1e07c1` 将新导出的来源镰刀显式设为 `source-classified`：按真实原生 CropBlock 成熟状态用 EMPTY 掉落并复位，VegetationBlock 交原生普通破坏，可可等其他类型不再因 Bukkit Ageable 被误收。旧手写白名单缺省 `legacy-ageable` 保留；新策略与旧列表混用会拒绝而非静默忽略。四类瓜茎及附加原生／Cookery tag 黑名单保留。原生统计／饥饿和完整 loot 的提交边界、回调后的部分副作用均明确记录；异常不会被未认证耐久回执覆盖。

普通原生植被破坏的主手损耗通过真实 PlayerItemDamageEvent／PlayerItemBreakEvent、原 NMS 对象、槽位、数量及完整非 Damage 组件核对；每挥来源只按已经证实的损耗更新期望，支持主副手正常多株和断裂，未知替换或回调重入停止并报告。来源物品同时从铁锄改为铁剑材料并显式导出 2000 耐久、附魔值 5、燧石修复、来源攻击属性及磨损；效率规则使用锁定 1.20.1 的 87 项成员，不混入目标新版 instant-mining 规则，创造模式破坏按来源覆盖允许。旧库存不被自动重写。

最终根 `test shadowJar acceptanceJar` 通过 **813 项 Java、92 套件，0 失败／错误／跳过**；根 Python **257/257**，功能台账校验通过。新增未来启动 smoke 核对 CE 实际解码后的镰刀组件，它目前仅已编译。生产 JAR SHA-256 为 `5ff78072243d06e8cf28df59a7f03cd9c02757b2a5535171fabc0c8fa56fb364`，探针为 `1edd0d2dae7fa867beb9285ac32bf0c0b22f9508054f09b2f349cd8dd88f0f35`；新 `kitchen-sickle-1.zip` 为 `32ac83dcb54301ccf3e017e9a4a41f36292f4a2a94df9ab17915ca43a19e6bfe`。ZIP CRC、103 项精确 food PDC 和新组件清单已复核，仍为 1,432 物品、84 方块、1,515 模型、612/612 配方。

用户选择先继续代码完善、完整实服窗口稍后安排，因此新材料／组件、原生 companion、observer 和玩家收割仍 **NOT_RUN**；旧 sc8 不能替代本批运行证据。C14 保持 `unit_tested`，没有把全部镰刀策略、原生事件、并发重载或保护宣布完成。来源与兼容边界见[实现记录](research/cookery-source-sickle-2026-11-20.md)，本批产物和检查见[验证记录](research/cookery-source-sickle-validation-2026-11-20.json)。

## 2026-11-20 原生模板迁移前置整合

`fe5c048` 整合五类厨房的不可变语义侧车及独立的 1.21.11 NMS 迁移适配器。它核对完整来源 palette、位置、体积、已知方块实体和两条箱子战利品引用，以有界原生 NBT 读取器解析固定源数据；迁移后拒绝原版状态／属性被静默吞掉，并在尚未发布的内存模板中恢复真实 CE 状态、保留迁移后的原版 NBT、重建原生排序的全新 palette。旧九版 NmsBridge 不变。新增 8 项侧车检查与 3 项原生读取／配额／产物 ABI 检查；主工作区 `test shadowJar acceptanceJar` 为 **699 项 Java、86 套件，0 失败／错误／跳过**。

该产物的生产 JAR SHA-256 为 `95551f93a1aa02abcb2b7fa25c9bcd2bed6113848c30c35573f4b93a2f9e3a00`，探针仍为 `ba620d2104427f5aebf261a70814f7025dea0bea603500da567b8fbb57f42a40`。实际 NMS 来源读取覆盖五份固定 NBT；**真实 manager／CE 注册表下的 prepare、发布、原生池接入、自然村庄选择与在线生成／重载屏障仍未验收或实现**。该新 JAR 没有借用下方 sc8 的旧冻结产物运行结果。三次前置测试失败分别为缺测试运行依赖和配额夹具先碰到原生格式长度上限，原 XML／JAR／日志均保留；最终配额测试仍要求不变的 8 MiB 计账上限在分配前拒绝。详情见[迁移前置实现与检查范围](research/cookery-village-template-migration-2026-11-20.json)。

用户已选择先继续代码完善，完整实服内存窗口稍后安排。下一轮必须使用新的冻结候选，不复用 sc8 失败世界；三作物功能台账及完整自然村庄状态继续保持未完成。

## 2026-11-20 严格堆叠复验与来源档案

全新 `sc7/paper-pack-1` 的严格启动检查确认 103 项食物 PDC 字符串已全部匹配，但恰好 19 项含原版效果的食物仍未通过实际 `ItemStack.isSimilar`，仅 84 项完成检查。该候选在工作流之前停止；CE 资源 worker 停止超时，运行器最终强制结束，服务器退出 1，整轮仍为 **FAIL**。原世界、日志、JFR 和报告完整保留，不复用为修复候选。Bukkit 三参数 `PotionEffect` 实际默认 `ambient=true`；生产构造已显式使用原生食物的非 ambient、显示粒子与图标参数。严格堆叠断言保留，失败时新增完整序列化物品和 consumable JSON 诊断。旧玩家库存不被重写，旧 PDC 文本仍可解码。

镰刀另修复前置领地／接管事件中来源手被替换的问题：在回调前锁定实际交互手的完整单位组件、数量和主手槽位，回调及后续候选之间重检；来源变化不再进入内置收割或按取消接管扣耐久，已提交的收割仍按次扣原工具耐久。新增 18 个主副手、组件／数量／槽位、取消接管和提交后漂移回归。

本批根 `test shadowJar acceptanceJar` 通过 **688 项 Java、84 套件，失败／错误／跳过均为 0**；根 Python **256/256**。新增的五类厨房原始 NBT 与固定来源哈希一致，使用有界不可变读取器，7 项 Java 来源档案测试及 18 项村庄 Python 测试均通过；这只是模板迁移的来源前置，未启用自然生成。生产 JAR SHA-256 为 `1626840542b74285ebd2f4cb9ad1246a6ddd63771d95d352fa9a8a9493e2b8f6`，探针为 `ba620d2104427f5aebf261a70814f7025dea0bea603500da567b8fbb57f42a40`；资源包仍为 `kitchen-crops-3.zip`。`sc8/paper-pack-1` 已通过严格食物 103/103（含实际堆叠）、附魔构造 5/5、资源工作流和正常停服 0，托管包 SHA-256 为 `6080b9f0f383f7a6fafe3de98bcde9bcabfe748d1aff27f13f1da8ecda5c8487`。随后 `sc8/paper-core-1` 仍 **FAIL**：两名玩家初次均读取 14,419 项资源、一次真实 epoch 1→2／工作流完成后，A 的第二次 reader 在 JVM 初始化时无法预留 384 MiB 堆，B 的对应读取在收尾时取消；服务器正常退出 0。失败世界和报告保留，不补算第二轮或复用该世界，C14 继续 `unit_tested`。完整失败、哈希和检查范围见[严格堆叠复验记录](research/cookery-food-stackability-2026-11-20.json)。

历史 GP2 Folia JFR 的归一化解码发现一条以报警区域线程为调用方、与报警窗口重叠的 **9.467 秒 `HandshakeAllThreads`**；不是等长 GC／全局 safepoint 暂停。最长主级 GC 暂停为 **47.123 ms**，握手没有任务栈和目标线程信息，根因继续 **OPEN**。见[两次不同 watchdog 的证据与边界](research/folia-watchdog-audit-2026-11-20.md)。

## 2026-11-20 食物组件实服发现与修复

`sc6/paper-core-1` 使用下方 660 项检查对应的组合 JAR，正常停服且服务器错误列表为空；双人三批共六次官方 reader 均退出 0、各读取 14,419 项资源，两轮真实重载／工作流以及三作物种植、主副手采果、重复／并发采果和 doTileDrops 组通过。整轮在普通镰刀番茄收割时仍 **FAIL**：CE 直接掉落与生产构造的 `food_v1` JSON 字段顺序不同，严格完整组件检查拒绝将它们视为同一物品。该失败世界和原始输出保留，不以局部通过覆盖。

修复共享食物导出器，按 Java record 顺序输出全部嵌套字段，统一饱和度与效果概率的浮点文本；没有放宽物品字节／组件断言。Python 与 Java 共用 103 项 BASE 食物／茶饮 golden，逐项比较精确 PDC 字符串或 UTF-8 字节，另验证旧字段序和旧整数文本仍可正常解码。启动 smoke 保留原有检查，并要求直接 CE 物品的原始 PDC 精确匹配生产编码、实际 `isSimilar` 可与生产 BASE 物品堆叠。

最新本地检查为 **662 项 Java、82 套件，0 失败／错误／跳过**；根 Python **252/252**、系列 Python **78/78**、connected Node **279/279**。新 `kitchen-crops-3.zip` SHA-256 为 `a3f68c026c7440153444cd306374ce043dc7825dc7ab74df98c3fb1efd1d6c45`，ZIP CRC 与包内全部 103 项 PDC golden 匹配；仍为 1,432 物品、84 方块、1,515 模型和 612/612 来源配方。生产 JAR 仍为 `26a37d7187766b4990a53ca7c01622e098fd6606d1c763eb479586051f952457`，新增严格 smoke 的探针为 `3d3173839e73ae723a3190121e8a8fe4e4a8ad2e5d60424c0fb2f19969b18bec`。新包和探针须在全新 sc7 实例复验；不得复用 sc6 或把旧包当作已修复。

## 2026-11-20 村庄战利品组合检查

固定来源导出器、两张原生箱子表、37 个等权菜谱选项、CE token 转换与失败恢复代码已整合。整次 token 转换持有 CE 资源操作 lease 和同一配方快照；PDC 仅保存小型 schema 3 UUID／SHA-256 指针，完整有界日志保留原生抽签，避免超过 NBT 字符串大小限制。错误类型、缺失／篡改日志、容器变化、重入或仍待抽签的表与 PENDING 并存时均保持拒绝交付；不声称跨文件／区块崩溃原子性。详情见[战利品实现与限制](research/cookery-village-loot-2026-11-20.md)。

当前组合根工程 **660 项 Java、81 套件，0 失败／错误／跳过**；根 Python **250/250**、系列 Python **78/78**、connected Node **279/279** 通过。根 `test shadowJar acceptanceJar` 均完成；日志分别为本地 `build/village-crops-integrated-1.log`、`build/village-crops-python-1.log`、`build/crop-reader-node-1.log`。生产 JAR SHA-256 为 `26a37d7187766b4990a53ca7c01622e098fd6606d1c763eb479586051f952457`，探针仍为 `763851896c0ff526a76f40ee76ab46a26be5a0516529de54a2f3f22cdc0de3dc`。组合 JAR 尚未实服验证；下方 sc5 属于更早的 `4bcc9c5` 冻结候选，不可混用为本批证据。

五个厨房仍未加入自然生成池，导出清单继续 `naturalVillageIntegration=NOT_IMPLEMENTED`；原生模板迁移、有效池增量接入、CE 世界生成存储与 controller、在线重载屏障及实服证据仍须完成。精确调用链和限制见[原生结构接入研究](research/cookery-village-native-integration-2026-11-20.md)。

## 2026-11-20 三作物推进

主分支本轮提交 c3642ae22fc5252bf6da22ae745cd39be994b054 已推送。该 SHA 的 GitHub Actions 44645778952 三个 job 全成功：Java tests and Shadow JARs、CE and plugin independence checks、Importers and feature ledger。

番茄、辣椒、生菜有 24 个真实 CE 龄状态与可种子种植；主副手均能成熟采果；持骨粉先采果且不扣粉；成熟镰刀操作使用空工具来源掉落、按实际交互手做完整来源快照。源配置加 minecraft:maintains_farmland，服务端选择形状为空碰撞、随龄2–9/16；客户端原版轮廓仍为 tripwire 替代。功能台账 C14 保持 unit_tested，客户端、保护、CE reload 与真实生长仍须实服验收。

完整检查：605 Java（76套JUnit）0失败/错误/跳过；314 Python（根236＋系列78）；271 Node（source-crops64）。资源包 kitchen-crops-2.zip SHA-256 0385c35b62dd7a6869b8466ddf85ef6d7b9732e826860c61550309d5e9dd03e0。Paper/Folia真实 source-crops runtime 仍 NOT_RUN；两个旧 bootstrap 不完整，日志/退出状态分开留存，见 build/CONTINUE-CROPS-2026-11-20.md。

**2026-11-20 后续复验：** 修复重载期间读取暂不可用注册表时的探针轮询；connected runner 要求新 epoch、8 个规范物品、三个作物方块及 24 个龄形状全部就绪，随后才算重载完成。`5fd3f7e` 本地全量复验通过 605 Java、236 根 Python、78 系列 Python 和 272 connected Node 测试；核心 Java、NMS、探针、Shadow JAR 均已编译。一次不受限测试 JVM 因 Windows 页面文件分配失败退出；改用串行、384 MiB 测试 fork 后 605 项测试全部通过。最新 JAR 哈希及失败记录见本地 `build/CONTINUE-CROPS-2026-11-20.md`。

重载修复提交 `5fd3f7ef1cc9cc154db5d684b3d97036b726dfb7` 已推送；其 GitHub Actions run [44658803770](https://github.com/addxiaoyi/SenLuo_Plugin/actions/runs/44658803770) 已完成且通过。

独立 Paper bootstrap `sc3/paper-pack-1` 已正常退出 0：food 103/103、enchantment 构造 5/5、CE default workflow 完成、托管包 CRC 与 24 个模型校验通过；托管包 SHA-256 为 `ed7f5ac70f6c9766d1aa00506c7ce01a9a57795869821ba03ff6dd8040224801`。该证据不含作物真实交互。旧 `sc3/paper-core-1/2` 均失败；第二轮在真实 `ce reload config` 完成之前就因轮询读取暂缺的种子定义退出，两个玩家的资源读取不能算重载验收。全新 `sc4` Paper/Folia 实例已准备并锁定 JAR、ZIP、EULA、依赖哈希，均为空白世界且未启动；其 JAR 后来已有新修订，不再作为最终候选。下一步用新编号和当前构建重新锁定实例，在 Paper 完成两次真实 reload→workflow→双客户端下载及官方 reader，再对 Paper、Folia 分别完成 `seed → verify → empty`。不要复用 sc3 失败实例。

**归因更正：** 对固定运行 JAR `CraftEngine 26.9.1` 的调用顺序复核确认，`ce reload config` 在 items/blocks 与延迟任务结束后才派发 `CraftEngineReloadEvent`；原先“完成事件提前发送”的推断不成立。失败发生在事件前的轮询窗口。探针及形状重绑现在显式等待 `CraftEngine.instance().isReloading()` 为 false；该门槛也阻止新一轮重载期间把暂缺注册表当作可用状态。

最新本地复验为 **619 项 Java（78 个套件，0 失败／错误／跳过）**、根 Python 236、系列 Python 78、connected Node 272 全通过。新增 6 项调度回归使用 CE 真实资源操作 lease 验证互斥与释放；8 项参数化回归直接调用 CE `CropDrops`，确认成熟种子范围为无时运 1–4、时运 III 1–7。验收器此前的 `1+3×时运` 上限已纠正；规范物品观察也恢复生产 food-baking 路径。调用顺序、失败边界及仍未完成项见[作物重载与掉落复核](research/cookery-crop-reload-2026-11-20.md)。当前生产 JAR SHA-256：`07018c648f2eb1980d5bcba86669d9228cc96d8c26674ec88734e7b075acf1f4`；探针 SHA-256：`763851896c0ff526a76f40ee76ab46a26be5a0516529de54a2f3f22cdc0de3dc`。这些新产物尚未完成实服验收。

`4bcc9c5` 的精确 GitHub Actions run 44665437006 已通过。对应 `sc5/paper-pack-1` 资源预启动通过且正常退出 0，托管包 SHA-256 为 `4ab0b4ae2ec88e78366abcdeeca8a932c14363a55b1e55e5b7f595540737e5ef`。随后 `sc5/paper-core-1` 观察到附魔物品重启读回 5/5、两次真实重载 epoch 1→2→3 和两次工作流，但第三批官方 reader JVM 原生内存分配失败，最终仍是 FAIL；每人只有前两批各 14,419 项资源读取完成。原始运行、正常停服结果及 `hs_err_pid14104.log` 保留。独立复读同一原始 ZIP 时，384 MiB／SerialGC／单处理器的 reader 在 16.703 秒内完整读取相同 14,419 项资源并退出 0；这仅校准 reader，不补算失败 core。运行器据此降低诊断 reader 的内存开销，保留 65 秒时限与全部断言，并增加每次进程的有界 stdout／stderr、真实退出码、信号和 JVM fatal log。新增回归后 connected Node 为 **279/279** 通过。下一轮必须采用新实例编号。

## 三种来源作物推进中

番茄、辣椒和生菜已导出为 3 个真实 CE 方块、24 个龄状态及可种植种子，使用农田、光照、邻株密度、骨粉和固定来源掉落规则。番茄与辣椒成熟时主副手右键均各取一果并回到龄 5，持骨粉也按来源先采果且不扣骨粉；生菜右键保持 PASS，镰刀携带实际交互手，按来源空工具掉落并回到龄 0。三作物配置原生 `minecraft:maintains_farmland` 标签，使 1.21.11 干农田能识别上方作物；实际原生标签仍由实服探针核对。服务端选择框为 2–9/16 高、碰撞为空；原版客户端的选择轮廓仍为分配的绊线外观。

2026-11-20 根工程本批 **605 项 Java 测试**全过，失败、错误和跳过均为 0；**6 项作物来源转换测试**通过，功能台账 C14 暂记 `unit_tested`。新副手／镰刀重点回归单独通过 28 项，随后又完成上述全量测试。Paper/Folia 的真实玩家交互、自然成长、取消回调、CE 重载与三次启动验收正在补齐，不能从单元测试推定通过。新资源包包含 84 个方块、1,432 个物品和 1,515 个已检查模型；先前运行证据中的旧包计数及产物哈希仍属于各自冻结候选。五类村庄厨房、结构池与原生随机战利品不包含在此三作物实现中。

资源包预启动的首候选因工具中断缺失退出回执，第二候选在 Paper 服务器重映射期间因 Windows 虚拟内存不足退出，尚未到达作物玩法。相应原始产物、日志及崩溃报告保留；没有调整验收服务器堆、操作系统内存或 watchdog。上述失败不列为通过，后续使用新的实例和运行编号复验。

## 在新设备恢复

1. 克隆仓库并切到 `main`。已有工作区先检查本地改动，再用 `git pull --ff-only` 同步。
2. 按 [新设备构建](../README.md#新设备构建) 恢复仓库同级 `.references/` 下的五个固定源码 checkout，并安装两组 Python 依赖。上游地址与提交见 [来源锁定](research/organization-checkouts.json)。
3. 从仓库根目录运行厨房和系列导入检查，然后跑 Python、Java 测试和 JAR 构建。Windows 可在 PowerShell 使用以下命令。

```powershell
git clone --branch main https://github.com/addxiaoyi/SenLuo_Plugin.git
Set-Location SenLuo_Plugin
# 先按 README 恢复固定源码、.venv 和 JDK
.\.venv\Scripts\python.exe tools\export_cookery_catalog.py --source ..\.references\KaleidoscopeCookery --check
.\.venv\Scripts\python.exe series\tools\import_sources.py --check
.\.venv\Scripts\python.exe tools\build_all.py
```

4. 重新导出 [厨房内容包](../examples/kitchen-pack/README.md) 和 [四个独立系列内容包](../series/README.md#构建与验证)。按 [隔离服准备](../README.md#隔离服准备) 安装 JAR、内容包、CraftEngine 运行 JAR 和默认资源。生成包、原版客户端、Paper/Folia 运行 JAR 和测试世界需在新设备准备。

## 功能差异

| 插件 | 仍需实现或对齐 | 已有代码、需要实机验证 |
| --- | --- | --- |
| Cookery | 612 条来源配方均已导入。补原料获取与外部标签映射、原料链、旧厨具资源差异、旧档导入与菜单编辑。独立 Chef 职业受原版客户端注册表硬边界限制；五类村庄厨房结构仍未实现，需独立推进。继续对齐茶旗平滑摆动、墙面交互形状、厨具碰撞、水浸、茶壶支撑、动物桶 NBT、附魔获取和铁砧限制。 | 原版客户端茶旗双面纹理／墙面朝向／动画、锅铲油态和农夫套装。38 种大菜的营养和 FOOD 效果、主副手、整份取食盘，5 种盖饭的 Shift／玩家 2×2／自动合成器。竹筛雨天、玻璃类遮挡、顶部及侧面漏斗、锁定和满目标、漏斗矿车。厨具与容器在多人、保护、旧档、爆炸、热重载、卸载及 Folia 跨区下的状态和物品守恒。12 类效果逐项验证。 |
| Doll | 双格抽奖机模型、投币与动画音效。自定义 Bedrock 玩偶、专用实体物品、移动玩偶的姿态与持物变换、精确碰撞、旋转与流体物理。电脑界面使用原版背包菜单，模组界面仍有差异。 | 已验 `doll_0` 九轴菜单、拆装及该九轴样例正常重启；其余摆件与其他姿态的重启、抽奖取消／重启／奖品回收、付费兑换与收藏仍待实服覆盖。投掷、弹跳、骑乘、幻翼携带、实体卸载及保护边界。 |
| Tavern | 野葡萄自然生成、藤架连接和精确形状、复杂酒桶／管道及酒桶液面、调酒混色和连接家具、剩余自动化及非玩家饮用归因。冰桶是旧清单名称，固定来源中尚未识别对应注册或类，不能视为已确认的功能规格。 | 燃烧瓶投掷与四种储物家具的燃烧瓶链、14 款文字展板已有代码和单元回归，完整玩家流程、全部状态及画面仍待验收；橡木椅／罂粟板／空地面燃烧瓶的有界协议场景单列于下，不扩大到投掷、满载储物或异常恢复。已验果盆一份带 PDC 标记的未加工发光浆果正常重启与单次取回；果盆八档液面和六种汁液、不同步的液量恢复、跳踩与满盆守恒仍待验收。酒桶熟成和倒酒、雪克杯转装和释放时序、三类葡萄成长规则、龙头红石和保护、37 项饮品效果表及自定义效果事件。 |
| Deco | 当前导入报告有 414 条聚合差异，涉及 overlay、组件和物品标签、模型分支、多交互盒、库存家具、脚本、自动连接、碰撞及座位。 | 12 木种椅子的空垫／16 色椅垫、12 木种静态厨娘凳和 24 条石切配方已有代码及单元回归；厨娘凳没有来源未定义的坐下或椅垫事件。橡木红垫代表路径见下方独立协议检查点；其余木种／颜色、保护、座位和显示仍待验收。已验沙发红色左段拆装、正常重启和交易取消／换槽／同步重入；其余状态转换、颜色和形态的重启存档、座位在状态切换后的表现，以及其他脚本家具的保护和多人边界仍待验收。 |
| MusicPlus | 原乐器 Bedrock 几何、第一人称持有与演奏动作、键盘输入、自定义乐器音色与客户端合成器、持续声部。 | 手持乐器右键入口、音色和高低音、长 MIDI 和稠密音符、换曲／停止／离服清理及多人听音效果。 |

厨房的 612 条来源配方均有导出配置。包括两条保存四槽数据的便携蒸笼配方、一条保留组件的厨刀锻造，以及座具、桌具、吊绳、油块、稻草块、灯笼、垃圾桶和稻草人。逐条对应关系见厨房 ZIP 的 `cookery_kitchen/recipe-parity.json`。

逐项明细见 [厨房上游差异](COOKERY-PARITY.md)、[系列移植矩阵](../series/docs/PORTING-MATRIX.md)、[Deco 导入报告](../series/docs/deco-import.json) 和 [玩家验收表](../series/docs/ACCEPTANCE.md)。

## 2026-11-19 燃烧瓶、酒馆展板与木椅

本轮新增范围按 `unit_tested` 登记，源码与测试入口见功能台账 T05、T06、F04。前序候选的有界原生 API 结果保留在[历史玩法回归证据](research/series-gameplay-regression-2026-11-19.json)，当前三样例协议场景另列于下。四个系列包当前静态报告为 2,038 个物品定义、1,592 件家具、141 条配方、2,802 个可达自定义模型，引用错误与额外资源警告均为 0；厨房另计。这不改变历史运行候选的产物哈希或解码数量。

- 燃烧瓶使用永久 `minecraft:consumable` 组件和原生雪球投射物，保留主副手、蓄力、放手及同区域火焰／保护检查。四种储物家具（瓶架、斜酒架、圆酒架、地窖柜）本轮只接入燃烧瓶链，不代表其他瓶装物和剩余家具交互已完成。飞行实体不跨卸载或重启保存。实现与回归见 [`Molotov`](../series/tavern/src/main/java/net/kaleidoscope/tavern/Molotov.java)、[`MolotovController`](../series/tavern/src/main/java/net/kaleidoscope/tavern/MolotovController.java) 及[投掷](../series/tavern/src/test/java/net/kaleidoscope/tavern/MolotovTest.java)、[储物](../series/tavern/src/test/java/net/kaleidoscope/tavern/MolotovControllerTest.java)测试。
- 14 款酒馆展板通过原生 Dialog 编辑；支持文字染色、发光／墨囊、封蜡、花纹与对齐。原文最多保存 320 个 UTF-16 单元，显示最多 8 个 CE 文字行；普通拆下只掉落当前花纹的空白展板，文字不随掉落物携带。实现及回归见 [`SandwichBoardController`](../series/tavern/src/main/java/net/kaleidoscope/tavern/SandwichBoardController.java)、[控制器测试](../series/tavern/src/test/java/net/kaleidoscope/tavern/SandwichBoardControllerTest.java)、[状态测试](../series/tavern/src/test/java/net/kaleidoscope/tavern/SandwichBoardStateTest.java)及[变换研究与算术合同](research/board-render-research.md)。合同验证不等于 GPU 字体和可读性验收。
- 12 木种椅子各有空垫和 16 色椅垫，另按源静态模型导入 12 木种厨娘凳，共 24 条石切配方。厨娘凳没有坐下或椅垫事件。实现与回归见 [`WoodenSeatController`](../series/deco/src/main/java/net/kaleidoscope/deco/WoodenSeatController.java)、[控制器测试](../series/deco/src/test/java/net/kaleidoscope/deco/WoodenSeatControllerTest.java)和[来源导入测试](../series/tools/test_deco_seating.py)。

当前冻结构建通过 **923 项 Java 测试**：Cookery 582、common 34、Doll 43、Tavern 186、Deco 64、MusicPlus 14，失败、错误和跳过均为 0。**282 项 Python**（根工具 204＋系列 78）和 **207 项 Node 场景契约测试**通过；厨房与系列两个来源导入 `--check` 也通过。上述数字属于构建、单元与静态／场景契约层；下方原生运行结果保留其历史候选的产物身份。

前序冻结五插件 JAR 候选在 Paper 132 的 `paper-run-final-2`（70.301 秒）与 Folia 14 的 `folia-run-final`（154.193 秒）各通过原生 CE 回归：每端核对 43 个定义、431 个变体与 235 个物品；实际放置并移除 9 件代表家具（2 款文字展板、1 把木椅、1 个厨娘凳、1 个地面燃烧瓶及 4 种储物家具），完成 9 次二进制 NBT 进程内往返，并生成、清理各 19 个真实储物显示实体。探针使用对应运行 UUID、所属区域调度、真实控制器及 CE 显示工厂；运行器要求资源工作流完成标记、ZIP CRC 和正常停服，两端退出码均为 0、`errors=[]`、没有强杀。这是该候选的服务端 API 放置及进程内保存／恢复，不是玩家交互或服务器重启验收，也不自动适用于后续新 JAR。

两端最终托管包另经官方原版 1.21.11 客户端代码离线解码，每包均读取 **14,419 个资源**：1,023 个 blockstate、4,276 个物品定义、6,292 个模型、50 个其他二进制资源、161 个其他 JSON 和 2,617 张 PNG；20 个命名空间，活动 overlay 为 `ce_overlay_75-97`。这不证明账号登录、GPU 字体／画面、碰撞或音频正确。

静态报告的缺失引用与额外资源警告为 0，不等于运行日志无警告。两端各保留 **4 条上游模型越界 UV 提示**：`doll_271` 的 3 个面和 `doll_722` 的 1 个面；CE 提示可能影响 26.1 及以上客户端烘焙，当前目标仍为 1.21.11。这与先前已经解决的 5 条缺模型／纹理引用警告不同；固定上游 UV 没有为清空日志而被修改，未来客户端兼容与实际显示仍待验证。

首次 `paper-run-1` 与第二候选 `paper-run-final` 的真实失败、当时产物哈希与日志均保留在玩法回归证据中。最终修复依照 CE 原生时序：同几何变体切换不重复检查自身占位，展板在 `spawn` consumer 内的 `onLoad` 尚无有效元数据实体时延后刷新，再由插入后的 `onPlace` 恢复。成功结果没有覆盖失败历史，也不关闭历史 Folia watchdog 根因。复现入口见[本轮原生运行步骤](../series/docs/ACCEPTANCE.md#本轮原生回归复现)。

以下两处数据安全修复仍以单元回归为证；原生放置探针没有驱动玩家回收或椅垫退款。地面燃烧瓶回收在不可逆移除前保存带唯一标识的完整来源物品记录。CE 原生销毁的同步回调结束后，按原槽安全交付；原槽被占用则重新规划库存，不覆盖回调新写入的物品。移除／交付异常，以及原家具已移除后的交付取消、满包或离线，均保留人工核对记录；记录明确要求先核对原家具与玩家实际库存，确认未交付后才人工恢复一次，绝不自动重放或退款。

木椅的正常玩家取消在 `FurnitureBreakEvent` 阶段处理。CE 已进入不可取消的 `preRemove/destroy` 后，抛异常不能保留原家具；退款掉落取消／被改写、忙态或坏档等未结算椅垫转存完整人工恢复记录，基础椅的原生掉落单独结算。该记录只用于核对和恢复未结算椅垫，不代表家具仍在，也不自动重复返垫。对应回归包含真实 CE `BukkitFurniture.destroy` 的正常与异常收尾路径。

燃烧瓶储物家具强制移除另有分层人工恢复：正常写入完整 NBT 并刷盘；写盘失败在日志保留已编码 NBT，无法编码则逐槽优先保存原始物品字节，再尝试带 DataVersion 的 Paper JSON。组件级降级标为 `BEST_EFFORT_NOT_GUARANTEED_COMPLETE`，字段失败另标 `recovery_incomplete`，不冒充完整物品；一个坏槽不会截断后续健康槽。SNBT 也无法渲染时记录 `BEST_EFFORT_INCOMPLETE_SNBT` 与独立家具 UUID、世界、ID 和坐标，不重复渲染坏 Tag。真实 CE 销毁收尾回归验证这些故障不会阻断基础家具掉落；记录均须人工核对，绝不自动发放。

上述异常归档新增 11 项 Molotov 单元合同，属于 Tavern 186 项的一部分，不代表满载储物家具或异常回收已在实服发生。三样例协议场景仅检查空地面燃烧瓶的正常回收；其他新功能的完整玩家流程、独立卸载／热重载、第三方保护、Folia 跨区域与原版客户端画面仍为 OPEN，也不能从前序 `01778f8` 的三个家具样例推导本轮新 JAR 的未测流程已通过。全系列 `accepted=[]`，E06 许可证仍 `blocked`，历史 CE watchdog 根因继续 OPEN。

### 木椅、文字展板与地面燃烧瓶协议检查点

独立 `--restart-suite --scenario gameplay` 场景只覆盖一把橡木椅红垫、一块空白到罂粟花纹文字展板和一个空地面燃烧瓶。最终同组五插件、探针及场景在 Paper 132 `gp2/paper-run-6` 和 Folia 14 `gp2/folia-run-5` 各完整通过 `seed → verify → empty`。六阶段服务器／客户端退出码均为 0、`errors=[]`，均正常停服，无超时或强杀。每端三阶段使用该端冻结的托管包，每阶段两位协议玩家各以官方 1.21.11 代码读取 14,419 项资源；完整源码、依赖、产物、检查点及原始收据哈希见[本轮有界协议证据](research/series-gameplay-connected-acceptance-2026-11-19.json)。

下列为各阶段控制台 `Done` 就绪用时，不是整个场景或整轮的耗时：

| 平台与最终运行 | seed 就绪／秒 | verify 就绪／秒 | empty 就绪／秒 |
| --- | ---: | ---: | ---: |
| Paper 132／`paper-run-6` | 45.896 | 36.560 | 35.766 |
| Folia 14／`folia-run-5` | 38.693 | 55.324 | 33.991 |

两位普通生存协议玩家执行取消一次椅垫交易、装垫、真实 `show_dialog/custom_click_action` 输入、展板染色／发光／蜡／换花纹，首次正常重启后比较原 UUID、来源物品及完整状态，剪回红垫并实际拾取基础椅和空白罂粟板，另一玩家空手直接回收地面燃烧瓶。第三次启动要求原位置无家具、无世界遗留物，库存组件账本与独立 seed 回收增量一致，两秒后再查无复活或增产。库存证据为每人 36 个存储槽与光标，不含盔甲和副手；方法与限制见[协议复现](../series/docs/ACCEPTANCE.md#木椅文字展板与地面燃烧瓶的三阶段协议复现)。

本轮失败均保留：Paper 首次资源 URL 主机名不符、第二轮原生 Dialog 包格式不符、第三轮因 API 夹具缺来源物品而丢失基础椅；修正夹具后沿用严格掉落断言，观察与重启阶段不补来源物品。Folia 首次仍出现 `ChunkFullTask.run:98` 的 5.9948197 秒 watchdog，第二轮遇 Yggdrasil 公钥 TLS EOF，第三轮进程异常退出 `4294967295`（-1）、客户端 `ECONNRESET`，没有正常停服；第三轮原因尚未证实，Windows 较早的内存不足事件仅为线索。第四轮 seed 通过，verify 在展板回收的移动等待中超时，虽已唯一回收红垫和椅且服务器正常退出，整轮仍失败；最终位置接近目标不能单独证明碰撞原因。客户端局部成功、后续干净复跑或正常退出均不能覆盖对应失败，watchdog 根因继续 OPEN。

共享步行修订为强制转向前停车、转向后重新核对到达与移动目标，并补最近物理状态诊断；原有 5 秒上限、唯一掉落、逐槽组件及指定拾取者断言均未放宽，另有 21 项专项合同。旧 Paper4 虽通过，因共享场景源码随后改变，只保留为历史协议候选，新候选必须双端重新完整复跑。

移动修订后的 Paper5 首轮 seed 通过，但 verify 在当前有效碰撞盒的有界攻击后仍未移除椅子，因而失败；红垫已唯一拾取，服务器无错误并正常停服也不覆盖该断言。该轮原世界、产物、源码和日志继续保留。进一步核对固定 CE 26.9.1 实现后确认，椅子和展板均需三次连续命中，间隔超过 2000 毫秒会重置计数；旧脚本在击打之间读取双人完整快照，可能跨过该窗口。

修订后的击打段仅用只读 `gamecombat` 获取实际 `FurnitureHitEvent`／`FurnitureBreakEvent` 收据，核对当前碰撞盒、原 UUID、操作者、区域归属、事件最终取消值、原生命中次数、递增序号和不超过 2000 毫秒（含边界）的间隔；最多仍只攻击三次。收到原生破坏后再恢复双人完整快照，独立核对家具消失、规范掉落及指定玩家完整组件守恒。新增 37 项合同，Node 当前为 207 项；未改变生产掉落规则或放宽断言。最终两端每件家具均实际收到三次 hit 和一次紧接的 break：Paper 椅子相邻间隔为 90／150 毫秒、展板为 150／150 毫秒；Folia 椅子为 141／150 毫秒、展板为 99／151 毫秒。序号分别为椅子 hit 1–3／break 4，展板 hit 5–7／break 8，均未取消且在所属区域。

Paper6 期间另一次只读主机检查遇到 PowerShell 初始化／分页文件错误，独立采集器轻测试也记录过 .NET 内存异常后 Python 正常完成；原始 host observation 单独保留。这些观察不等同 Minecraft suite 失败，也不建立服务器异常的因果解释；未修改 JVM 堆、Windows 内存、watchdog 或其他项目的进程。当前六阶段的干净结果不覆盖此前 Folia watchdog 或其他失败，其根因继续 OPEN。

Chef 的[原版客户端边界研究](research/cookery-chef-vanilla-boundary-2026-11-19.md)区分独立职业与村庄结构：原版 1.21.11 不能仅靠数据包和资源包注册独立 Chef 职业；替换屠夫、静态 NPC 或服务端映射不能冒充完整原生 Chef。五类厨房的 NBT、processor、loot 和自然生成池接线是独立可实现工程，但目前仍未实现，不能用职业限制解释结构缺口。

## 2026-11-19 礼盒提交与饮品致死归因修复

礼盒只读取 STRING 类型的奖品记录，损坏类型不再从监听器抛错，也不覆盖原记录。入口核对事件物品与实际主手的完整组件和数量；交易事件结束后、写背包前再次检查插件仍启用、所选槽位与完整手持快照。仅切换热栏但不改变存储槽、交易回调禁用插件、组件或数量变化、取消与同步重入均保留现有交易守恒语义，成功交换之后才通知收藏。

血腥玛丽使用本次死亡 `DamageSource.causingEntity` 中的玩家，包括归属于该玩家的投射物；不会将环境或其他生物的致死来源回退到历史 `getKiller()`。MONITOR 处理先前未取消的死亡，回血仍发布可取消、可改额的 MAGIC 治疗事件，按回调后的最大生命封顶，并拒绝非法治疗额及回调中的死亡、离线、禁用和区域归属漂移。继续保留同区域限制，非玩家完整饮用链与跨区域归因尚未补齐。

农夫套装主规则原已存在，本轮只复用现有 `InventoryUtils.wrap` 解码入口并补回归，纠正“套装未实现”的旧文档。测试覆盖解码后的四槽完整 ID、两种草帽、精确药效参数、标准取消返回、自然过期行为，以及玩家实体调度、死亡、退出、退役与关闭；不将 mock 解码结果当作真实 CE 装备识别或客户端验收。

该礼盒与效果检查点当时累计 745 项 Java 测试通过：Cookery 582、common 30、Doll 43、Tavern 59、Deco 17、MusicPlus 14；Python 223 项（根工具 165＋系列 58）和 Node 场景契约 75 项通过，当时新增 Java 50 项。分层结果见[礼盒与效果回归证据](research/series-effects-gift-regression-2026-11-19.json)。下方 `01778f8` 的双端重启记录保留为该提交的历史证据，不作为本轮新 JAR 已实服通过的依据。原版 GPU 客户端、独立卸载／热重载、跨区、保护与性能、CE watchdog 根因和许可证条件继续按各自清单推进。

## 2026-11-19 事务与物品状态修复

家具交互入口使用原子闸门，覆盖保护回调和交易事件的同步重入。交易在取消、玩家状态及库存漂移检查之后才提交家具状态；沙发变体拒绝、换槽、家具失效时不扣染料。酒桶、瓶子、果盆、雪克杯和葡萄操作同样复核原状态；自动转移与 ticker 跳过正在交互的家具。抽奖投递和移动玩偶回收各有独立闸门，实体移除回调发生在库存提交之后，收藏先保存再发布通知。

真实协议验收首次发现沙发拆装后恢复默认样式。CraftEngine 26.9.1 先调用家具的 `onLoad/onPlace`，再恢复物品自定义数据；Deco 与 Doll 现会在成功读取物品状态后重新同步显示和未来掉落物。坏存档仍阻断操作并保留原始恢复数据。失败记录保留，未放宽重放断言。

MIDI 计时改为整数商与余数累计，精确处理 tempo 和 SMPTE 30-drop，极端分辨率安全处理乘法溢出；过密音符在解析阶段拒绝整曲，任务句柄登记检查曲目令牌。该轮当时共 668 项 Java、214 项 Python 测试通过，后续礼盒与效果检查点结果见上方历史回归。验收运行器现在严格核对启动 smoke、退出码、超时与正常停服，异常收尾清理资源下载和 Java 解码进程。

## 2026-11-19 重启持久化与定时器修复

新放置的抽奖机、酒桶和果盆没有对应保存键时，按正常空白状态加载；已知键中的错误类型、损坏内容或未知版本仍阻断操作，并保留原始记录。雪克杯适配 CE 在 `onLoad/onPlace` 之后才读取物品数据的顺序，先完成内容编码再同步家具内容与未来掉落物，失败时保留来源物品快照。

酒桶、果盆、雪克杯、龙头、葡萄和抽奖机的六种同步 ticker 不再捕获旧控制器。每次回调以元数据实体查当前映射并核对 UUID，再按控制器类型及同类序号定位；其他行为前置或重排不会让自定义 ticker 停止，同类多个控制器分别执行一次。当前映射、对应控制器或同类序号缺失时直接跳过，不回退到旧实例。

新增回归覆盖沙发红色左段、玩偶全部九轴姿态与未来掉落物的 `saveCustomData → NBT 字节 → 新控制器 → loadCustomData/onLoad` 恢复，玩家修改的 dirty 标记，容器内容恢复和损坏数据保留，以及 CE 真实 Dual/Composite 控制器的有界匹配与防重复派发。该重启检查点当时累计 695 项 Java 测试通过：Cookery 567、common 30、Doll 26、Tavern 41、Deco 17、MusicPlus 14；223 项 Python 测试通过：根工具 165、系列工具 58；75 项 Node 协议场景合同测试通过。

验收探针在 `FurnitureInteractEvent` 的 MONITOR 阶段只观察两名夹具玩家的交互并记录回执计数，取消事件也可见；计数与快照均限制在同一夹具区域。单目标交互只发送一次点击，随后等待该玩家回执增长与目标状态同时成立，并在每次快照核对物品、掉落等不变量；取消和无操作点击也须先收到回执。Doll 九轴逐次等待完整预期姿态和新菜单窗口 ID 后才点击下一轴，避免旧菜单与控制台快照先于网络交互造成误判。

双人并发剪取各向同一旧碰撞盒发送一次请求。首剪可能更换碰撞盒 ID，后请求因旧 ID 失效而不触发事件；此场景要求至少一名玩家的回执增长、两端看到空展板与唯一一朵掉落，缺第二份回执时还必须核对碰撞盒 ID 已更换。之后第二玩家再对新 ID 空剪，严格等待其回执并核对无额外掉落。报告分别记录尝试玩家与实际收到回执的玩家，不将两次发送写作两个控制器均已收到。拾取追踪可在网络实体消失时停止行走，随后仍须由服务端库存证明玩家归属、参与玩家相对基线合计恰好新增一件及原状态 PDC 完整；网络 `entityGone` 本身不视为拾取成功。这些是验收同步机制，不扩大既有验收范围。

展板测试的“满库存”仅指 36 个存储槽均已占用，同色红花仍可合并。记录唯一返花前库存必须不变；记录后只允许双方相对基线合计新增 0 或 1 件同 ID、同数据返花，其他槽位及快照中的 PDC 保持原样。进入下一夹具清库存前，服务端库存差分必须证明合计新增恰好一朵。需要腾格时，经普通库存点击将一组 64 圆石移入空副手，等待服务端存储槽腾出及副手网络状态；只接受光标恰好持有原圆石堆的合法中间态，光标归空后才继续。随后按网络掉落实体位置步行，拾取证明完成后回到原位。

提交 `01778f8` 对应的冻结候选已在 Paper 132 和 Folia 14 各由两名普通生存协议玩家，对同一世界完成 `seed → verify → empty` 三阶段正常重启；最终本地运行分别为 Paper12 与 Folia3。每阶段服务器与客户端退出码均为 0，服务器错误列表均为空。种子检查点、运行 JAR、资源包与场景代码哈希、首次失败和逐阶段结果见[本批正常重启证据](research/series-restart-acceptance-2026-11-19.json)。

本批正常重启只实证沙发红色左段、`doll_0` 九轴样例，以及果盆内一份带 PDC 标记的未加工发光浆果。重启后先观察原家具，再由玩家拆取沙发和玩偶并各拾取恰好一件，果盆恰好返还一份原标记浆果；重复空手取回无新增，第三阶段确认回收后的家具与原料没有复活或重复。酒桶、瓶子、雪克杯和抽奖机的持久化或 ticker 派发只有对应回归测试，本轮不证明其完整玩家流程；其他家具状态、独立区块卸载、热重载、跨区、原版客户端画面声音与全模块验收仍为 OPEN。下面的双人联机记录保留此前拆装验证的范围与时态。

最终两端共六次启动未报告服务器错误或 watchdog；此前 Folia2 在 CE shaded ByteBuddy 插桩进入 `FastNMSImpl.createSmithingTrimRecipe` 的调用栈上出现 6.3533891 秒 watchdog，完整失败和 JFR 摘要仍保留在上述证据中。该调用栈及同期 CPU 饱和只属于观察，根因仍为 OPEN；后续六次干净启动不说明已修复，也不抹除更早原生配方注册的 watchdog 记录。

## 2026-11-19 双人联机验证

构建插件解析在两个 Gradle 工程中优先使用 Maven Central，再使用 Gradle Plugin Portal，版本保持不变。首次远端检查在编译前遭遇 Maven HTTP 429，重试又未能从插件门户解析 Ant；原失败记录与修复说明保留在本轮证据中。

此前一轮候选 JAR 在 Paper 132 和 Folia 14 各通过两个普通生存协议客户端验收，客户端和服务器退出码均为 0，无服务器错误或 watchdog。沙发取消交易、切换热栏、第二玩家同步重入均不扣料；成功染色只扣一份，重复染色不扣料，红色左段拆下后恰好掉落一件并由玩家拾取重放，样式保留。`doll_0` 经真实四行菜单增加全部九轴，拆下、拾取、重放后数值完整保留。原锻造、蒸笼、稻草人和展板流程一并复跑，每位客户端均下载并用官方代码读取 14,203 个资源。产物与日志哈希、首次失败及最终结果见[该轮验收证据](research/series-polish-acceptance-2026-11-19.json)。这些结果不包含服务器重启持久化或 GPU 显示验证。

Deco 郁金香展板现已在 Paper 132 和 Folia 14 通过双人生存协议验证。装饰扣一朵，剪取随机返一朵，满背包仍会在地面产生掉落。交互或掉落被取消时保留装饰，两人连续剪取只出一份。详见[展板验收证据](research/deco-tulip-acceptance-2026-11-19.json)。

配方来源索引支持带空状态键的 CE 配置，对同一文件串行刷新缓存，损坏的 YAML 会拒绝保存。Folia 旧录制中的竹筛和精确配方加载约 20–45 秒；修复后的最终轮分别约 1.92 和 1.83 秒。该轮 Folia 五次复跑启动用时 31.423–56.413 秒，默认 watchdog 均未报警。原先停在 CraftEngine 配方预览原料注册的 5.59 秒样本未复现；它与已修复的重复 YAML 解析位于不同调用路径，仍需观察冷启动和负载下的表现。

两端各两个普通协议客户端实测通过：下载并解码每份托管资源包的 14,203 个资源；正常和 Shift 锻造各消耗一份材料、保留厨刀组件，取消 Shift 后库存不变；合成、放置并取回四份生面团和一个空蒸笼；取消一次稻草人破坏，随后两人在同区域连续击打，只掉落一个稻草人。见[复跑步骤](../tools/acceptance/connected/README.md)和[双端证据](research/series-connected-2026-11-19.json)。

仍需用支持 OpenGL 的设备和已登录的原版客户端核对画面、声音与账号认证。第三方保护、跨区域、热重载及高密度家具压力尚未验收；满背包仍需按玩法逐项核对。五插件功能差异见上表。公开分发条件见[上游许可证据](../series/docs/UPSTREAM-LICENSES.md)。

## 2026-11-18 交付记录

厨房 612/612 条配方已有来源和产物映射。系列包的 2,759 个可达模型通过静态检查，缺失模型和纹理警告为 0。原版 1.21.11 的物品模型解码器又发现 Deco 架上展示必须写作 `on_shelf`，导入器已修正。两端重新生成的托管包各有 14,203 个资源通过原版客户端离线读取。

五插件整合服使用 `--server-blocks 8000 --early-pack-load`。插件在 CE 读取包前注册所需类型，准备工具设置 `misc.delay-configuration-load: false` 和 `resource-pack.cache-resource-files: false`。此前在 Folia 默认延迟加载模式下，全局线程等待了 77.026 秒，同轮资源缓存并发写入导致生成失败。watchdog 阈值保持默认。另一次 Folia 重启在 CE 原生有序配方注册（`Ingredient.ofStacks`）出现 5.59 秒 watchdog，启动、资源生成和保存随后完成。相同配置在独占的复测中重启耗时 74.513 秒，未再报警。配方注册耗时继续跟踪。各次启动的日志摘要、包哈希与探针结果见[双端验收记录](research/series-runtime-2026-11-18.json)。

1. 使用支持 OpenGL 的机器和已登录的原版 Java 1.21.11 客户端，连接目标服，接受服务器资源包，核对茶旗、厨房家具、Deco 架上工具、玩偶、果盆和演奏界面。本机 demo 创建窗口时报告 GLFW 65542。
2. 用两名普通玩家覆盖保护、满背包、取消、重复点击、跨区和重载。优先检查 Folia 稻草人连续击打，拿取与回收蒸笼四槽物品，普通和 Shift 锻造的扣料与返还。记录前后物品、组件和掉落数。
3. 下一阶段按上方功能差异推进，另测高密度家具与多人 MSPT、内存，完成分发许可复核后再评估正式发布。

## 2026-11-17 验收增量

- 当时工作区以 `251ad5a` 为基线。本轮新增的隔离服工具会把四个系列 ZIP 和 shared ZIP 解包到 CraftEngine 可加载的目录，并拒绝旧 JAR 名称混用、恶意 ZIP 路径和 base resource 覆盖 managed pack；还支持从 CraftEngine 26.9.1 默认配置复制 `block.serverside-blocks`。
- `build/acceptance/i254` 使用 Paper/Folia 1.21.11、Java 21、CraftEngine 26.9.1、`server-blocks=6000` 启动。两端真实加载 `cookery_kitchen`、`doll`、`tavern`、`deco`、`music` 和 `shared` 六个 CE 目录；Paper/Folia 均登记 63 个厨房方块、5,474 个厨房内部状态，茶旗 4,032 个状态，缺失/多余均为 0。状态检查器范围是注册与存档缓存，不包含方块放置或客户端证明。
- Paper/Folia 的 `ce workflow default` 均生成、验证、压缩并托管资源包。`brown_mushroom_block` 两端有自动槽位变化，但 23 个 appearance 的模型、旋转和 uvlock 语义等价；比较器明确不证明客户端显示或跨服资源包可互换。Folia 仍有约 5.998 秒 CraftEngine 延迟加载 watchdog，保持 OPEN。
- 当时 Python 门禁为根工具 104 项、系列工具 54 项，均通过；固定 Cookery catalog 与系列导入检查通过。资源包校验仍报告部分上游 Deco/旧 Cookery 模型或纹理缺失，原版客户端和玩家闭环尚未验收。

## 2026-11-18 导入增量

- 已同步远端 `1d283d6` 的安装与双端运行修复。新增 11 条合成和 3 条石磨配方，来源导入数升为 550，剩余 62 条。目标标签映射记在厨房 manifest 和配方清单的 `targetTagMappings`，上游同名标签优先。
- Deco 旧食物物品 ID 通过转发模型兼容，蛙卵果冻补齐 GUI 模型，迷之菜粒子使用现有盘纹理。Tavern 灯具按 1.21.11 使用铁链贴图。额外导出资源的自定义依赖检查当前仍记录 5 条警告，原版资源需用目标客户端核对。
- 以下为当时的导入进度，整合复测见上方 612 条交付记录。

## 2026-11-18 蘑菇配方增量

- 固定 Forge 1.20.1 标签 `forge:mushrooms` 的两个成员为原版棕色蘑菇和红色蘑菇；定义取自 Forge 47.3.0 universal JAR（SHA-256 `a3c07e6b33fe8a4b42fdb4841a37e3ffda62797366c7050c481d799d6d35831c`）内 `data/forge/tags/items/mushrooms.json`（资源 SHA-256 `5c689ad6d0c3abb7af662644c0d539f591d8faa88be36afa598f8f4e6fca29f2`）。新增明确映射并保留两个原料选项。炒锅和高汤锅各导入 4 条，配方总数升至 558/612，剩余 54 条。
- 相关炒锅/高汤锅配置现分别为 225/105 条。之后的完整厨房包、双端运行和原版资源读取结果见上方交付记录。

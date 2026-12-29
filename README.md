# Capsule Arena Combat Port

**Capsule Arena Combat Port** is the first released module of [SD Craft](https://crabmods.com/#research), a Minecraft mecha project inspired by SD Gundam Online. The framework runs on Minecraft Java 1.21.1 with NeoForge. It loads mechs, moves, weapons and effects from content packs. Battle rooms, AI practice and co-op missions are separate mods. The hangar is planned as another one.

**Capsule Arena Combat Port** 是 [SD Craft 机甲项目](https://crabmods.com/#research) 首个发布的模块，负责机体操控、战斗和自定义内容加载。对战房间、AI 对练和合作任务由独立模组提供，机库也计划做成独立模组。

## Choose your mods / 选择模组

The framework keeps its mod ID and eleven built-in mechs with 20 forms. Add only the parts you want. Install the same set and versions on the server and on every client. The add-ons need framework 0.1.66 or newer.

| Mod | Adds |
| --- | --- |
| Combat Port (this repository) | Creative placement, piloting, combat and content packs |
| [Capsule Arena](https://github.com/CrabMods/CapsuleArena) | **B** opens rooms with team, personal, deathmatch, leader, Grid and Tag modes |
| [Capsule Arena AI](https://github.com/CrabMods/CapsuleArenaAI) | World practice through `/capsuleai start 90001 90002 medium` and `/capsuleai stop`, and AI practice rooms when Capsule Arena is installed |
| [Capsule Arena Maps](https://github.com/CrabMods/CapsuleArenaMaps) | Seven maps, two of them co-op missions, and a mission data-pack format. Needs Capsule Arena |

只装框架即可放置并驾驶十一台内置机体（共 20 个形态），其余模组按需添加。Capsule Arena 提供按 B 打开的对战房间，Capsule Arena AI 提供 AI 对练，Capsule Arena Maps 提供地图和合作任务并依赖 Capsule Arena。服务器和所有客户端要安装相同的组合和版本，扩展模组需要框架 0.1.66 或更新版本。G 键机库暂不可用。

For third-party gameplay see [adding a mode / 第三方玩法接入](docs/framework/ADDING_A_MODE.md). Each add-on builds on its own from the released framework JAR. To check them together, keep the checkouts in sibling directories named `CapsuleArenaCombatPort`, `CapsuleArena` and `CapsuleArenaAI`, and build from this root on Java 21.

```powershell
.\gradlew.bat :jar -PcoreOnly
.\gradlew.bat :verifySplit
```

The first task builds the framework alone. The second builds all three archives, compiles integration fixtures, runs the focused rules, API and pilot tests, then uses Python 3 to inspect class boundaries and embedded assets. The complete historical test suite also needs its matching reference inputs.

## Install / 安装

Install the [framework JAR](https://github.com/CrabMods/CapsuleArenaCombatPort/releases/tag/v0.1.73) on Minecraft Java 1.21.1 with NeoForge 21.1 and Java 21 (Windows x64).
In Creative mode, choose a mech in the Capsule Arena tab and right-click the ground to pilot it. Right Shift dismounts. The assembly kit and the hangar shortcut are inactive in this version.

公开版内置十一台自制机体，共 20 个形态，无需外部资源包。在创造模式的「胶囊竞技场」物品栏选择机体，对着地面按右键即可驾驶，右 Shift 离机。演示中的第三方机体不随框架提供。

Combat pop-ups follow each player’s Minecraft language. Chinese settings show Chinese labels. Other languages use English, including HIT, SMASH!, CRITICAL, GUARD and BREAK. The content pack determines which badges appear.

战斗飘字跟随每位玩家的 Minecraft 语言设置。简体和繁体中文分别显示对应字形，其他语言默认显示英文。具体显示哪些提示取决于内容包。

## Gameplay showcase

| [Watch in English on YouTube](https://www.youtube.com/watch?v=lkzFxe83Pkw) | [在 B 站观看中文版](https://www.bilibili.com/video/BV1GXyKzTEDg/) |
|:---:|:---:|
| [![A winged mech on a sunlit bridge in Minecraft](docs/media/capsule-arena-en.webp)](https://www.youtube.com/watch?v=lkzFxe83Pkw) | [![樱花桥上的机甲与夕阳光影](docs/media/capsule-arena-zh.webp)](https://www.bilibili.com/video/BV1GXyKzTEDg/) |

The trailer shows scripted gameplay with shaders and AI pilots. Big Blue, Reset Dragon, Kurohane and Corona are included in the public release. The Gundam units shown in the video are not included.

本片为开启光影后的游戏实录，由脚本与 AI 操控。公开版内置蓝色大肥鱼、重置神龙、黑羽女仆和封神骑士。视频里的高达机体资源包不随框架分发。

[Support SD Craft on Patreon](https://www.patreon.com/CrabMods_Team) · [在 Patreon 支持 SD Craft](https://www.patreon.com/CrabMods_Team)

Your support helps us test updates and build original mechs. The framework and all eleven built-in mechs are free.

赞助完全自愿，用于版本测试和原创机体制作。战斗框架和十一台内置机体均可免费使用。

## Development

Use Java 21. Use a C compiler on PATH to build the bundled Lua runtime. Build the framework JAR with Gradle.

```powershell
.\gradlew.bat jar
```

## Photon shader compatibility

If rounded unit surfaces show triangular patches in Iris, use the optional
[Photon compatibility tool](tools/photon/README.md) to generate a separate shader pack.

## Install content

With no external packs configured, the framework JAR loads its eleven bundled
built-in mechs with 20 forms out of the box ([list](docs/framework/BUILT_IN_MECHS.md)). When external packs are
installed, those built-in default units automatically coexist (merging with
custom standalone packs, adapting missing mechs into an external content identity root). If an installed
collection provides any form of a built-in mech, that whole mech comes from the collection.

Each entry in `capsulearena/content-roots.txt` points to a collection
directory with its `content-identity.json` and immediate child packs
containing `pack.json` or `pack.mcmeta`.
For the default `capsulearena/packs/` installation, copy the **contents**
of the exporter collection into `packs/` so each pack is directly beneath
that directory. Add-on collections require their base collection and its shared tables. Install matching protocol packs on the server and client
for multiplayer. A Minecraft media resource pack can be enabled separately
from `resourcepacks/`; it supplies textures and sounds. It can also provide an animated
sniper frame through the scoped camera overlay definition.

The Capsule Arena creative tab lists the initial forms identified by the unit
catalogue. A host can hide additional stage items by listing their item IDs
in the `capsulearena:hidden_creative_items` item tag in a data pack. This also
hides those items in creative search.

The content protocol, combat kernel, runtime and glTF converter are in
`framework/`. See the [framework design](docs/framework/DESIGN_TARGET.md)
and [AI guide](docs/framework/AI.md). For local SDGO media conversion, see [SDGO to Capsule Arena Exporter](https://github.com/crabsatellite/SDGO-to-CapsuleArena-Exporter).

## Versions

See [v0.1.71 release notes](docs/releases/v0.1.71.md) for recent changes and the
[v0.1.4 release guide](docs/releases/v0.1.4.md) for supported platforms, the
matching exporter, and installation steps.

## Pack compatibility

Use the [content protocol specification](framework/content-protocol/SPEC.md)
to identify pack types and schema versions. The
[exporter guide](https://github.com/crabsatellite/SDGO-to-CapsuleArena-Exporter#输出协议与版本)
documents what each command writes. When a release adds an output type or
changes a format, list the minimum supported framework version, whether older
packs still load, and one fixture verified against both the exporter and the
framework.

For a directed form family, `runtime/unit_form_routes.json` lists its inventory
root and the source, destination and event for each route. The host observes
manual input, skill activation or deactivation, ammunition spent from the
selected weapon and elapsed time since entering a form. The server discards
these observations when the actor leaves its form or room.
Each animated route selects a clock for its exact source, destination and bank
from `runtime/form_route_action_timing.json` or the existing paired-form clock.
The optional `withoutChangeMa` and `withoutChangeMs` arrays in the route timing
table declare edges whose active carrier model lacks `change_ma` (bank zero,
destination carrier) or `change_ms` (bank one, source carrier). Each entry
names its `source`, `target` and carrier `model`. The host checks the bound
model and action table before using the existing animation-free Wait path.

Capsule Arena Combat Port 0.1.57 and later accept schema 3 of
`runtime/charge_weapons.json`. A weapon can declare `holdStartUpdates` to
choose when its first stage starts. Schema 2 continues to start on update 11.

## License

Project code is available under the [Apache License 2.0](LICENSE). See [NOTICE](NOTICE) for
project attribution. NeoForge template
files retain their [original notice](TEMPLATE_LICENSE.txt). The bundled Lua
source and generated native library retain the Lua copyright notice.

# Architecture

Village & Pillage Backport brings 1.14's villages, villagers, raids and the rest of Village & Pillage to 1.12.2.
Code: `src/main/java/com/exiledradio/villagerbackport/`. Entry points: `VillagerBackport` (the `@Mod` class, modid
`villagerbackport`) and `ModConfig` (`config/villagerbackport.cfg`).

## Layout

| Class | Path | Notes |
|---|---|---|
| `ModConfig` | `ModConfig.java` | Every setting, one nested class per category. 1,902 lines; the code quality plan (Q6) splits it later. |
| `Content` | - | None. Registration is per feature: `block/ModBlocks`, `item/ModItems`, and a `*Content` class in each feature package (`BambooContent`, `BuildingContent`, `CatContent`, `CrossbowContent`, `FloraContent`, `FoxContent`, `IllagerContent`, `TraderContent`). |
| `ClientSetup` | `client/ClientSetup.java` | Renderers, screens, client self-test hook. Each feature's client half is in its own `client/` subpackage. |
| `Owners` | - | None. This mod uses no Core ownership table; it registers its blocks itself (it shipped them first, Rule 1 of [docs/BACKPORT_FAMILY_PLAN.md](docs/BACKPORT_FAMILY_PLAN.md)). Future MC pairs: `compat/FutureMc`, `migrate/FutureMcPairs`. Yielding to other mods is in place: crossbow in `CrossbowContent`, raids in `raid/Raids`, ominous bottle in `migrate/OminousBottles`. |
| `NetworkHandler` | `network/NetworkHandler.java` | The channel and its packets. |
| `LookAndFeel` | `lookfeel/LookAndFeel.java` | 1.14's panorama and look pieces for Core's presentation module. |

Other top-level classes:

- `GuiHandler`: opens the workstation screens (the barrel uses vanilla's chest window).

Outside the code root, `src/main/java/mezz/jei/api/` and `src/main/java/yalter/mousetweaks/api/` are compile-time
stand-ins for JEI's and Mouse Tweaks' interfaces; `devJar` leaves `mezz/` out.

## Features

| Package | What it is | Vanilla version |
|---|---|---|
| `babies` | Redrawn baby villagers, foxes, cats and pandas (client only), shown with Game Drops Backport | 26.1 |
| `bamboo` | Bamboo, scaffolding, bamboo jungle, pandas | 1.14 |
| `block` | The twelve workstations, bell, lantern, their containers, recipes and tile entities | 1.14 |
| `building` | New stairs, slabs, walls, smooth stone, wood signs | 1.14 |
| `cat` | Cats and 1.14's cat spawner | 1.14 |
| `client` | Screens, renderers, villager skins, trade screen overlay | - |
| `compat` | Future MC, JEI, LittleMaid, Trade Stages, Village Names; `VillagerAccess` (reflection into villager fields) | - |
| `crossbow` | Crossbow, its enchantments and advancements | 1.14 |
| `data` | Villager type (biome outfit) and per-villager data | 1.14 |
| `flora` | Cornflower, lily of the valley, wither rose, new dyes, suspicious stew, leather horse armor | 1.14 |
| `fox` | Foxes, sweet berry bushes | 1.14 |
| `home` | Beds as homes, sleeping, bed breeding, panic, iron golem spawning, `/village` | 1.14 |
| `illager` | Pillager, ravager, patrols | 1.14 |
| `item` | Banner pattern items | 1.14 |
| `job` | Employment: workstation claims, work, farming, pathing | 1.14 |
| `lookfeel` | Look and feel declaration for Core | - |
| `mechanics` | 1.14's changes to existing things (and 1.18's illagers) | 1.14, 1.18 |
| `migrate` | Future MC stand-ins, old ominous bottle remapping | - |
| `network` | Packets | - |
| `raid` | Raids, Bad Omen, Hero of the Village, Raids Backport bridge | 1.14 |
| `restock` | Restocking twice a day at the workstation | 1.14 |
| `trade` | Pricing, gossip, levels, trade tables (one table per installed backport, 1.14 to 26.4) | 1.14 |
| `trader` | Wandering trader and trader llamas | 1.14 |
| `village` | Workstation pieces added to 1.12's villages | 1.14 |
| `village/modern` | 1.14's jigsaw villages and pillager outposts (1.18.2 templates where they differ) | 1.14, 1.18.2 |
| `worldgen` | `Placement114`: 1.14.4's structure spacings and salts | 1.14.4 |

## What comes from Backport Core

Checked from the imports of `com.exiledradio.backportcore`. Details: [Core's API](https://github.com/ExiledRadio/BackportCore/blob/main/docs/API.md).

- Look system: `presentation.*` (`Presentation`, `GameVersion`, `Contribution`, `LookArea`, splashes, panorama,
  option screens).
- Settings screen: `settings.Setting`.
- CraftTweaker changes: `tweak.*` (`RecipeTweaks`, `TweakList`, `TweakRecipe`, `TweakArrowRecipe`).
- Shared blocks: `shared.SharedBlocks`, `shared.campfire.*` (the campfire is Core's).
- Structures and worldgen: `structure.*`, `worldgen.StructurePlacements`, `worldgen.FlatWorlds`,
  `worldgen.FeatureSource`, `locate.*` (`/locate`), `map.MapIcons`.
- Terrain: `terrain.*` (`TerrainHeights`, `WorldHeights`, `FlatTerrain`, OTG/RTG/BoP adapters).
- Waterlogging: `waterlog.Waterloggable`, `waterlog.Waterlogging`.
- Game events: `gameevent.*`.
- Poses: `pose.*`.
- Trades: `trade.TradeRegistry`.
- Smithing upgrades: `smithing.SmithingUpgrades`.
- Recipe books: `recipe.book.*` (smoker and blast furnace books).
- Creative tabs: `creative.CreativePlacement`.
- Advancements: `advancement.AllEffects`.
- Future MC migration and duplicates: `migrate.*`, `duplicate.DuplicateBlocks`.
- Mechanics: `mechanics.BlockRules`.
- Dynamic Trees: `compat.DynamicTrees`.

## Moving into Core 1.6.0

- Q1 (mob-model and animation library, still testing, branch `claude/q1-model-lib`): `babies/client/model`'s
  `ModelPart`, `PartDefinition`, `PartPose`, `MeshDefinition`, `Cube`, `CubeDeformation`, `CubeListBuilder`,
  `LayerDefinition`, `BabyModel` and `HeadedModel` move to Core `client.model`; `AnimationChannel`,
  `AnimationDefinition`, `AnimationState`, `Keyframe`, `KeyframeAnimations` and `KeyframeAnimation` to Core
  `client.anim`. `babies/client/BabyModels`, the four `Baby*Model` classes and `FoxBabyAnimation` stay.

## Coremod

None, and no Mixin: villagers are reached through events and reflection (`compat/VillagerAccess`). The reasons are in
[docs/COMPATIBILITY.md](docs/COMPATIBILITY.md). The three patches mechanics needs are Core's.

## Self-tests

Tests live in `src/selftest/java/com/exiledradio/villagerbackport/selftest/` (plus `raid/RaidTestAccess`). `build.gradle`
adds that folder only when `-Pselftest` has a value and passes it to the run as `villagerbackport.selftest`.

```
./gradlew runServer -Pselftest=all            # every server test (delete eclipse/world first)
./gradlew runServer -Pselftest=locate,trades26  # named tests, comma-separated (names in SelfTestRunner)
./gradlew runServer -Pselftest=census         # benchmarks: jobvillage, census, night*
./gradlew runClient -Pselftest=client         # title-screen look-and-feel check, read from the log
./gradlew runClient -Pselftest=clientbabies   # 26.1 babies in a flat world
```

Each run ends with `SELFTEST DONE pass=N fail=M`. A test run puts the test classes in the jar, so build the release
after the last test run (`gradlew build --rerun-tasks`).

- `tools/flat/selftest.sh [preset]`: runs the `flat` test in a fresh superflat world, then puts `server.properties` back.
- `tools/building/selftest/BuildingSelfTest.java`: the building blocks' test, kept out of the tree; copy it in to run.

## tools/

| Folder / script | What it does |
|---|---|
| `babies/textures.py` | Copies 26.1's baby textures from the 26.3 client jar |
| `babies/png_rgba.py` | Rewrites keyed (tRNS) PNG transparency as alpha for 1.12.2 |
| `building/generate.py` | Blockstates, models and lang entries for the building blocks, from `BuildingTable` and `SignWood` |
| `building/selftest/` | The building blocks' self-test (see above) |
| `flat/selftest.sh` | Superflat self-test runner |
| `lang/` | `build_langs.py` (the family's 18 languages), `vanilla_text.py` (Mojang's vanilla text per language) |
| `village-port/` | Converts 1.14.4's (and 1.18.2's) village and outpost structures, pools and loot; see its [README](tools/village-port/README.md) |

## docs/

Plain Markdown: hand-written plans, API notes, patch notes and checklists, read on GitHub and in the editor and
diffed with the code. Nothing generated.

- [BACKPORT_FAMILY_PLAN.md](docs/BACKPORT_FAMILY_PLAN.md): the family's rules (ownership, compatibility).
- [COMPATIBILITY.md](docs/COMPATIBILITY.md): why no coremod, raids, Raids Backport, SRG names used.
- [PILLAGE_PLAN.md](docs/PILLAGE_PLAN.md): raids, Hero of the Village, pillagers, phases.
- [V14_COMPLETION_PLAN.md](docs/V14_COMPLETION_PLAN.md): the parallel streams that finished 1.14.
- [streams/](docs/streams/): one file per stream (bamboo, building, campfire, cats, flora, foxes, mechanics,
  trader, village blocks).
- [FLETCHING_TABLE_PLAN.md](docs/FLETCHING_TABLE_PLAN.md): the fletching table's Saw and Arrows tabs.
- [TRADE_AUDIT_26.md](docs/TRADE_AUDIT_26.md): every 26.3 trade checked against ours.
- [CREATIVE_TABS.md](docs/CREATIVE_TABS.md): where each item sits in the vanilla tabs.
- [CORE_REQUESTS.md](docs/CORE_REQUESTS.md): what this mod asked of Core.
- [IN_GAME_CHECKLIST.md](docs/IN_GAME_CHECKLIST.md): checks only a person in game can make.
- [curseforge/](docs/curseforge/): the CurseForge description, changelogs, screenshot list and icon generator.

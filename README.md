[![Backport Family](https://media.forgecdn.net/attachments/2272/93/github-banner-v3-png.png)](https://www.curseforge.com/minecraft/mc-mods/backport-core)

# Village & Pillage Backport

Brings 1.14's villages to Minecraft 1.12.2. Villagers take jobs from workstations, restock twice a
day, price their trades by supply and demand, and remember who you are. They claim beds, sleep at
night, breed on free beds rather than doors, and call an iron golem when frightened.

Ported from decompiled 1.14.4 sources, not from memory: the pricing formula, the restock rules, the
gossip weights and decay rates, the golem spawn conditions and the sleep pose are the ones 1.14 uses.

Needs [Backport Core](https://www.curseforge.com/minecraft/mc-mods/backport-core) 1.7.0 or newer. The
release jar is `Backport-VillageAndPillage-<version>.jar`.

## Building

```
gradlew build
```

Output lands in `build/libs`. Requires JDK 8.

`forge_version` in `gradle.properties` **must stay at 14.23.5.2847**: it is the last 1.12.2 Forge
build that publishes a `-userdev.jar`, which is the only format the ForgeGradle 2.3 fork here can
consume. The mod runs fine on later Forge builds; only the build toolchain is pinned.

Set `deployDir` in `~/.gradle/gradle.properties` to have `gradlew deployToInstance` copy the jar
straight into a test instance.

## What is in it

* **Twelve workstation blocks**: lectern, barrel, composter, cartography table, fletching table,
  smithing table, loom, blast furnace, smoker, grindstone, stonecutter, bell. All functional, not
  decorative.
* **Employment**: villagers claim a nearby unclaimed workstation they can path to, take its
  profession, work at it during working hours, and lose the job if the block goes.
* **Restocking**: twice a day, at the workstation, on 1.14's timing rules.
* **Supply and demand**: prices move with how heavily a trade is used, shown on the trade screen
  with the struck-out original price.
* **Gossip and reputation**: trading, curing, hurting and killing villagers all move a per-player
  score that decays and spreads between villagers.
* **Beds**: claimed as homes, one villager to a bed, slept in at night, used for breeding and for iron golem eligibility.
* **Iron golems**: spawned on 1.14's rules, by panic or by gossip.
* **Raids**: Bad Omen in a village brings 1.14's raids: waves, a raid bar, the horn, captains with
  the ominous banner. The bell reveals raiders and sends villagers home; during a raid villagers
  gather and ring the bell, hide, then come out to celebrate. Heroes of the Village get 1.14's
  discount and gifts. Uses Raids Backport's raids instead when it is installed.
* **Crossbow**: 1.14's crossbow with Quick Charge, Multishot and Piercing, firework rockets and
  the four crossbow advancements. Not added when Future MC or Crossbows Backport supplies one.
* **1.14 trade screen**: scrollable trade list, level badge, experience bar, spacebar refill.

Server-side where it can be. Clients without the mod can join, but will not see the workstation
blocks or the new trade screen.

## Configuration

`config/villagerbackport.cfg`, every setting documented in the file: `restock`, `pricing`,
`trades`, `jobs`, `workstations`, `villages`, `homes`, `raids`, `display`, `compat`, `sounds`.

## Licence

MIT. Not affiliated with Mojang.

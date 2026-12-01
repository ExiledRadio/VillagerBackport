# Fletching table: Saw and Arrows tabs

Status: **approved 2026-11-30, built for 2.8.1** (Core 1.5.1). Differences from the plan: the slot names are
tooltips on the faded icons rather than printed labels (they don't fit in every language); the Saw settings kept
their names; no new texture, the screen draws from the stonecutter's, vanilla's crafting arrow and creative tabs.
2.8.2: the three slots are in a row on the saw's input line (the 2.8.1 column filled the panel from the title to
the Inventory label), and the tabs follow Core's creative tabs: 26 wide, 27 apart, under its 1.19.3+ look.

Vanilla's fletching table does nothing in any version, so everything below except the fletcher's job and
work sound is our own design. Where vanilla does define something (arrow recipes, tipped arrow yield,
sounds, potion behavior), we follow it.

## What exists today (release-1128, 2.8.1)

- `BlockFletchingTable` opens `GuiHandler.FLETCHING`, which is the stonecutter screen and container with
  `CutterKind.WOOD`. One input slot, one result slot, a 4x3 scrolling grid of cuts.
- Cuts come from `StonecutterRecipes.of(WOOD)`: crafting recipes read backwards, plus
  `extraFletchingRecipes`, minus `blockedFletchingInputs`, plus CraftTweaker's `mods.backport.Fletching`
  (Core 1.5.1, `RecipeTweaks.FLETCHING_RECIPES`).
- Taking a cut plays `ui.stonecutter.take_result`.
- No JEI page for either saw. JEI only has our smithing page.
- Future MC's fletching table has no screen of its own (block, model, recipe only).
- No backport in the family adds an arrow item. Nether Update's crossbow arrows are entities only.
  Game Drops' potions (freezing etc.) are `PotionType`s, so they tip arrows with no extra work.

## The screen

Two tabs on top of the panel, drawn like creative tabs (selected one joins the panel). Icons: oak planks
for **Saw**, an arrow for **Arrows**. Hover shows the name.

```
  ___________ ___________
 | [planks]  || [arrow]   |
 |   Saw     ||  Arrows   |
 +-----------++-----------+--------------------------+
 | Fletching Table - Saw                              |
 |                                                    |
 |  [in]      [ ][ ][ ][ ]  |#|          [out]        |
 |            [ ][ ][ ][ ]  | |                       |
 |            [ ][ ][ ][ ]  | |                       |
 |                                                    |
 | Inventory                                          |
 |  [player inventory, 3x9 + hotbar]                  |
 +----------------------------------------------------+
```

Saw tab: unchanged from today.

```
  ___________ ___________
 | [planks]  || [arrow]   |
 |   Saw     ||  Arrows   |
 +-----------++-----------+--------------------------+
 | Fletching Table - Arrows                           |
 |                                                    |
 |                                                    |
 |      [tip][shaft][feather]   ---->   [out]         |
 |                                                    |
 | Inventory                                          |
 |  [player inventory, 3x9 + hotbar]                  |
 +----------------------------------------------------+
```

Arrows tab: three slots in a row (tip, shaft, feather), an arrow, one result slot. No picker:
a set of inputs matches at most one recipe, as in a crafting grid. Empty slot outlines show a faint
flint, stick and feather so it's clear what goes where.

How it works:

- One container holds all four slots (saw input, tip, shaft, feather) plus the result. The inactive
  tab's slots are moved off-screen and refuse items.
- The tab button goes over the same enchant-button channel the cut picker uses (ids from 1000), and the
  open tab comes back as a window property. No new packets.
- Switching tabs returns whatever was in the old tab's slots to the player, as closing does.
- The screen opens on the tab you used last (client-side memory, not saved).
- Shift-click from the inventory: on the Saw tab as today; on the Arrows tab, into tip/shaft/feather by
  what the item is.
- Holding the mouse on the result / shift-clicking it crafts repeatedly, as the saw does.
- If one tab is turned off in the config, its tab button is not drawn and the screen looks as it does
  today. If both are off, the table does nothing, like vanilla.

## Arrows tab recipes

All counts are per one of each input. "Crafting" is what vanilla 1.12.2 / 1.14 gives.

| Tip | Shaft | Feather | Makes | Crafting gives |
|---|---|---|---|---|
| flint | stick | feather | **8 arrows** | 4 |
| glowstone dust | 1 arrow | - | **1 spectral arrow** | 4 dust + 1 arrow = 2 |
| potion (any) | 4 arrows | - | **4 tipped arrows** | not craftable |
| splash potion (any) | 4 arrows | - | **4 tipped arrows** | not craftable |
| lingering potion (any) | 8 arrows | - | **8 tipped arrows** | 1 lingering + 8 arrows = 8 (vanilla) |
| any modded arrow recipe (see below) | | | crafting's count x2 | its own |

Notes:

- **Plain arrows, 8.** Double the crafting table, the same saving the saw gives over the crafting grid.
  Ore dictionary is used: `gemFlint`/flint, `stickWood`, `feather`.
- **Spectral, 1 dust per arrow** instead of 2, and no arrows gained (crafting turns 1 arrow into 2).
- **Two rules, as built.** Arrows from scratch (no arrow going in) get the yield multiplier. Arrows made from
  arrows never come out more than went in and take half the other item per arrow, rounded up; spectral is that
  rule applied to vanilla's recipe. Tipped arrows keep their own counts below.
- **Tipped arrows from any potion bottle.** Lingering keeps vanilla's exact rate. A drinkable or splash
  potion tips 4, so lingering stays the better buy. The potion is used up and an empty glass bottle goes
  to the player (drinkable and splash only; lingering gives nothing back, as in vanilla's recipe).
- **Which potions:** every `PotionType` in the registry, so vanilla, Game Drops' (freezing, etc.) and any
  mod's. As in vanilla's lingering recipe, water gives Arrow of Splashing. Mundane, thick and awkward are
  refused, since they would make an arrow that does nothing.
- **Modded arrows:** read from crafting recipes, like the saw. A recipe counts if its output is an
  `ItemArrow` (Forge's base for any arrow a bow fires) and it is one of the two arrow shapes:
  - tip / shaft / feather in a column (vanilla's arrow shape): goes in as those three slots;
  - one arrow plus one other item (any count): the item is the tip, the arrows are the shaft.

  Yield doubles, inputs stay the same. Anything else is skipped. Vanilla's own three are listed by hand
  above and skipped by the scan.
- **Not included:**
  - Firework rockets. They're crossbow ammo, not fletching, and 1.14+ crafts them fine. Easy to add later
    if testers ask.
  - Wind charges. They're thrown, not shot from a bow, and Tricky Trials already crafts them.
  - Bolts or darts that aren't `ItemArrow`. Packs can add them by config or CraftTweaker.

## Feel

- **Saw tab:** unchanged, `ui.stonecutter.take_result`.
- **Arrows tab:** taking a result plays `entity.villager.work_fletcher` (1.14's own fletcher whittling
  sound, already in our sounds.json), once per tick like the saw.
- **Tab switch:** `ui.button.click`, as the cut picker.
- No animation; the 1.14 stonecutter has none either.

## Config (`workstations` section)

| Key | Default | What |
|---|---|---|
| `fletchingSawTab` | true | The Saw tab. Off: no wood cutting. |
| `fletchingArrowTab` | true | The Arrows tab. |
| `deriveFletchingArrowRecipes` | true | Scan crafting recipes for modded arrows. |
| `fletchingArrowYield` | 2.0 | Multiplier for plain and modded arrows over their crafting count. |
| `extraFletchingArrowRecipes` | {} | `tip+shaft*n+feather=output*n`, `-` for an empty slot. |
| `blockedFletchingArrowOutputs` | {} | Arrows the tab won't make. |

The existing three saw settings stay as they are. Their lang names gain "(Saw)".

## Hooks

- **GuiHandler:** `FLETCHING` opens the new `ContainerFletchingTable` / `GuiFletchingTable`, which reuse the
  saw's code for the Saw tab (the saw half is factored out of `ContainerStonecutter`, which the stonecutter
  keeps using unchanged).
- **Recipes:** new `FletchingArrowRecipes` (vanilla three + potions + scan + config + CraftTweaker), built
  on first use, cleared with `StonecutterRecipes.invalidate()` on world start.
- **CraftTweaker (Core):** `mods.backport.Fletching` keeps meaning the Saw tab, so today's scripts don't
  change. New `mods.backport.FletchingArrows`:
  ```zenscript
  mods.backport.FletchingArrows.add(<minecraft:arrow> * 12, <minecraft:flint>, <ore:stickWood>, <minecraft:feather>);
  mods.backport.FletchingArrows.add(<spartanweaponry:arrow_iron> * 4, <ore:nuggetIron>, <minecraft:arrow> * 4);
  mods.backport.FletchingArrows.remove(<minecraft:spectral_arrow>);
  mods.backport.FletchingArrows.removeAll();
  ```
  Tipped arrows are one built-in rule rather than a recipe per potion; `remove(<minecraft:tipped_arrow>)`
  turns the whole rule off. Needs a new `RecipeTweaks.FLETCHING_ARROWS` list and `CtFletchingArrows` in
  Core, plus `/backporttweaks fletchingarrows` and a section in Core's `docs/CRAFTTWEAKER.md`.
- **JEI:** two new pages, *Fletching Table: Saw* and *Fletching Table: Arrows*, fletching table as the
  catalyst on both. Tipped arrows show one recipe per potion type (as JEI's own tipped arrow page does).
  The stonecutter could get its page from the same code for free; included unless you say no.
- **Villager trades:** no change. The fletcher's trades are vanilla's.
- **Villager work sound:** no change (fletcher already whittles).
- **Future MC:** its fletching table has no screen. When both mods are installed and `futureMcDuplicates`
  keeps Future MC's block, right-clicking Future MC's table opens ours (both tabs). Same for the
  stonecutter is out of scope. `FutureMcPairs` migration is unaffected.
- **Stats:** today the table counts toward "Interactions with Stonecutter", since it's the same container.
  Vanilla has no fletching table stat, so the new container counts toward none.
- **Lang:** new keys (tab names, slot labels, JEI titles, config names/tooltips) through
  `tools/lang/build_langs.py` for all 18 languages.
- **Texture:** new `textures/gui/fletching_table.png` (tabs, both panels, slot outlines). Saw panel copied
  from `stonecutter.png`.
- **Docs:** description line 44 and the CHANGELOG entry; screenshot of each tab for the CurseForge page.

## Test plan

Dev server + client (Forge 2847), then the CraftTweaker rig `G:\VBPTest\crafttweaker`.

1. Saw tab behaves exactly as today: log to planks, planks to stairs, shift-click a stack, hold-click,
   scroll a long modded list.
2. Tab switch with items in slots returns them; closing with items returns them; reopening remembers the
   tab.
3. Arrows: flint/stick/feather gives 8; ore-dictionary stick and flint work; shift-click result crafts
   until an input runs out, one sound per tick.
4. Spectral: 1 dust + 1 arrow = 1 spectral.
5. Tipped: potion, splash and lingering of a vanilla effect; a Game Drops freezing potion; water gives
   Splashing; awkward refused; bottle returned for potion and splash, not lingering.
6. Modded arrow scan with a mod that adds `ItemArrow` recipes in both shapes (check Spartan Weaponry or
   Ice and Fire on a test server); config-blocked output disappears.
7. Config: each tab off on its own, both off (table does nothing), yield multiplier 1.0.
8. Dedicated server: open both tabs, craft on each; run `tools/sideonly_scan.py`.
9. JEI: both pages, catalyst, tipped arrow list, "show uses" on a potion.
10. CraftTweaker: add/remove/removeAll on both lists, `/backporttweaks fletchingarrows`, no errors in
    `crafttweaker.log`.
11. Future MC installed, its block kept: its table opens ours.
12. Lang: `build_langs.py` run, no missing keys in any of the 18 files.

## Open questions

- Version: 2.8.1 hasn't been tagged (last tag v2.8.0), so this could join 2.8.1 next to CraftTweaker, or go
  in 2.9.0. Core's part would join 1.5.1 for the same reason.
- Yields: 8 plain arrows and 4 tipped per drinkable/splash potion are guesses. Easy to change.

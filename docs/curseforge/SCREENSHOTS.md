# Images

Uploaded to the project's Images tab and linked from `DESCRIPTION.md` by URL. Listed here so
the page can be rebuilt without hunting for them.

| Shot | Where it sits | URL |
| --- | --- | --- |
| Trade screen | header | `1900/425/villagergui-png.png` |
| Twelve workstations | Jobs | `1900/426/workstations-png.png` |
| Stonecutter | The blocks actually work | `1900/423/stonecutter-png.png` |
| Fletching table | The blocks actually work | `1900/418/fletching-png.png` |
| Cartography table | The blocks actually work | `1900/421/map-png.png` |
| Loom | The blocks actually work | `1900/420/loom-png.png` |
| Rolled: Punch II | The blocks actually work | `1900/419/lecternmessage-png.png` |
| Demand pricing | Prices move | `1900/417/demandpricing-png.png` |
| Villager skin | Levels | `1900/424/villager-png.png` |
| Market stall | Villages | `1900/422/stalls-png.png` |
| Config screen | Config | `1900/416/config-png.png` |
| Village at night, raiders behind | header | `2169/791/vp-village-night-lantern-raid-jpg.jpg` |
| Plains village by day | Villages | `2173/996/vp-plains-village-day-jpg.jpg` |
| Desert village by day | Villages | `2173/992/vp-desert-village-day-jpg.jpg` |
| Snowy village | Villages | `2169/793/vp-snowy-village-jpg.jpg` |
| Taiga village with foxes | Villages | `2169/792/vp-taiga-village-foxes-jpg.jpg` |
| Villagers asleep | Beds and sleep | `2173/981/vp-villagers-asleep-jpg.jpg` |
| Rolled: line with its tooltip | Rerolling | `2173/994/vp-librarian-roll-tooltip-jpg.jpg` |
| Raid in progress | Raids | `2173/989/vp-raid-in-progress-jpg.jpg` |
| Pillager outpost | Raids | `2169/815/vp-pillager-outpost-jpg.jpg` |
| Wandering trader on a bridge | Wandering trader | `2169/789/vp-wandering-trader-cat-dock-jpg.jpg` |
| Pandas in bamboo | Bamboo and pandas | `2169/816/vp-bamboo-jungle-pandas-jpg.jpg` |
| Workstations around the bell (shaded) | gallery only | `2173/979/vp-workstations-jpg.jpg` |

All prefixed with `https://media.forgecdn.net/attachments/`.

Still worth capturing for the Images tab: an iron golem spawning and `/village` run at night with the bed boxes drawn.

## Revamp, 2026-12-01 (REVAMP_PLAN R2, R5)

This replaces only the weak shots: the librarian and raid shots that showed chat or the HUD, and the GUI shots cropped with black gutters, including the fletching table's old layout. It also adds one GIF. The workstation semicircle (`vp-workstations`) stays as published: the user turned down every closer version. The drafts were approved on 2026-12-01 and the finals are shot.

* **Where the scenes are built:** a copy of the instance's `Backport Showcase` world at `G:\VBPTest\showcase-vpnu` (Forge 2860, ports 26460/26461, the 1.5.1 jar set with V&P 2.8.2). Start it with `bash G:\VBPTest\showcase-vpnu	ools\start_server.sh`. Scripts: `toolsinals.py <name>` holds each shot's whole setup, `tools\scenespr_librarian.py`, `vpr_trader_offers.py` and `tools\guishots.py`.
* **Finals:** shot with the Backport Showcase shader setup (OptiFine HD U G5, Complementary Reimagined r5.7.1 at its defaults), 1920x1080, FOV 70, GUI scale 4 for the GUIs. The files are in `E:\MincraftModding\Releases\screenshot-scenesp-nu-revampinals`; none are uploaded yet. The fletching shots need 2.8.2's layout, and the instance still has 2.8.1.
* **HUD:** the capture client hides every HUD element except the one a shot is about. The librarian shot shows only the chat line, with chat cleared first so no teleport or command lines appear. The raid shot shows only the boss bar, with no hotbar, hand or sword.

| File | Replaces | Setup | In frame | Brightness |
| --- | --- | --- | --- | --- |
| `vp-librarian-roll-tooltip` | `2173/994` (Rerolling) | -542.5 64 -813.3 180 14, time 2000; the lectern broken and replaced until a book rolls, then chat opened and the roll line hovered | The cottage library, the new librarian by its lectern, the single "Rolled:" line with its tooltip | 83 |
| `vp-raid-in-progress` | `2173/989` (Raids) | 1658.5 71 862.5 -155.7 12, time 12000; a real raid started with `/raid start`, then the shot when wave 1 arrives | The posed raiders and the arriving wave at sunset, the raid bar alone at the top | 129 |
| `vp-raid-in-progress-close` | alternative to the one above | 1658.9 67.5 859.5 -152 10 | The same scene closer: ravager and rider, pillagers, the witch | 119 |
| `vp-trade-screen` | `1900/425` (Villagers) | a master weaponsmith parked at 663.5 64 214.5 with the full 1.14 list; camera 663.5 64 211.9 0 6 | The 1.14 trade screen over the village | 125 |
| `vp-demand-pricing` | `1900/417` (Villagers) | the same villager with demand raised on the coal trade | 15 coal struck through, now 27 | 125 |
| `vp-fletching-saw` | `1900/418` (Villagers) | the fletching table in the workstation square | The Saw tab cutting oak planks into stairs, a trapdoor and slabs | 64 |
| `vp-fletching-arrows` | new, beside the Saw shot | the same table | The Arrows tab: flint, stick and feather making 8 arrows | 68 |
| `vp-stonecutter` | `1900/423` (gallery) | the square's stonecutter | Stone bricks into slabs, stairs, chiseled and walls | 62 |
| `vp-cartography` | `1900/421` (gallery) | the square's cartography table | A map being zoomed out | 64 |
| `vp-loom` | `1900/420` (gallery) | the square's loom | A white banner with a blue saltire | 62 |
| `gifs/vp-villagers-working.gif` | new (Villagers) | the 13 villagers woken at work time, from the published workstation camera | The villagers at their job blocks, turning to work and wandering between stations | 13.2 MB |
| `vp-cats` | new (Everything else, after the cats sentence); live URL `2318/546/vp-cats-jpg.jpg` | `G:\VBPTest\showcase-vpnu	ools\scenespr_cats.py`; camera 638.5 66.4 204.5, yaw 180, pitch 7, time 6000 | A cottage living room: seven cat coats on the bed, the oak settle, the bookshelves, a barrel and a red rug | 0.45 MB |

### Found while shooting

* With the Saw input full, switching the fletching table to Arrows left the saw's recipe icons drawn over the Arrows slots (2.8.2).
* A villager summoned from the console with the unemployed nitwit career becomes a real nitwit, so summon an untraded librarian instead. NoAI villagers never unlock higher trade tiers (level-ups run on the AI tick), so the posed masters in the square have only their first tier.

## Icon

`project-avatar.png` in the project root is the 512x512 CurseForge avatar: a bed with the
emerald above it, on the same dark squircle with the lavender sparkles the other mods use.

The gem is traced off the one on the Tomes icon rather than drawn by eye - its silhouette,
facet vertices and colours were measured out of that image, so the two are the same gem at the
same size. The background colours, corner radius and sparkle colour come from there too, and
the bed's red and cream from the Death Overhaul heart and the Enchant Recipes book.

Sparkles are placed against the subject's own silhouette rather than a bounding box, so none
of them end up half-hidden behind the bed.

`docs/curseforge/icon.png` is the same file and `icon-400.png` is CurseForge's stated 400x400.
Run `python docs/curseforge/avatar.py` to regenerate all three.

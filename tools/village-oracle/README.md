# Village layouts against 26.3

`VillageOracle263.java` runs Mojang's own `JigsawPlacement` from the 26.3 server jar, without a server, and writes
every piece of a village or pillager outpost: element, turn, place, box, ground level and junctions.

```
javac -proc:none -cp "<server-26.3.jar>;<libraries>" -d out VillageOracle263.java
java -cp "out;<server-26.3.jar>;<libraries>" VillageOracle263 hills.txt hills 16
java -cp "out;<server-26.3.jar>;<libraries>" VillageOracle263 world.txt world <seed> <radius in chunks>
```

- `hills`: each of the six structures at n made-up seeds and chunks, on a made-up ground. The self-test `layout` lays
  the same ones out and compares every piece; its fixture is this file, gzipped
  (`src/selftest/resources/.../village-layouts-26.3.txt.gz`).
- `world`: every village and outpost that really starts near 0, 0, on 26.3's terrain. To compare, run the self-test
  in a Caves & Cliffs world (its dev jar in `eclipse/mods`, `level-type=cavesandcliffs`) with `LAYOUT_DUMP=<file>` and
  `LAYOUT_RADIUS=<chunks>` set, then `python compare.py world.txt <file>`.

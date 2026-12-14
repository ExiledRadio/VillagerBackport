"""Converts what changed in 26.3's villages and outposts after 1.18.2.

usage: convert263.py <v18 data root> <26.3 data root> <mod resources/assets/villagerbackport>

Data roots are data/minecraft folders: 1.18.2's holds structures/, 26.3's structure/ and worldgen/template_pool/.
Writes structures/v26_3/<kind>/... for each structure file whose converted blocks, size, jigsaws or entities differ,
and structures/v26_3/pools.json with the pools whose elements or weights differ from this mod's own (1.14's). Both
are read only for villages and outposts laid out as 26.3 lays them out.

The camel and the allays are skipped: Trails & Tales Backport and Wild Update Backport spawn them.
"""
import glob
import json
import os
import shutil
import sys
import tempfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import convert
import convert118
import nbt

KINDS = ("village", "pillager_outpost")


def classic(src, dest):
    """A 26.x structure file written back in 1.18.2's form: every palette entry a Name and Properties."""
    t = nbt.load(src)
    pal = []
    for p in t["palette"]:
        if isinstance(p, str):
            p = {"Name": p}
        elif "" in p:
            p = {"Name": p[""]}
        elif "id" in p:
            q = {"Name": p["id"]}
            if "properties" in p:
                q["Properties"] = p["properties"]
            p = q
        name = {"minecraft:short_grass": "minecraft:grass", "minecraft:iron_chain": "minecraft:chain"}.get(p["Name"], p["Name"])
        q = {"Name": name}
        props = dict(p.get("Properties", {}))
        if name.endswith("_leaves"):
            # 1.19's, always false here.
            props.pop("waterlogged", None)
        if props:
            q["Properties"] = props
        pal.append(q)
    t["palette"] = nbt.TagList(nbt.COMPOUND, pal)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    nbt.save(dest, t)


def element(e):
    t = e["element_type"].split(":")[-1]
    if t == "empty_pool_element":
        return {"type": "empty"}
    if t == "list_pool_element":
        return {"type": "list", "projection": e["projection"], "elements": [element(x) for x in e["elements"]]}
    if t == "feature_pool_element":
        return {"type": "feature", "projection": e["projection"]}
    return {"type": "single", "projection": e["projection"], "location": e["location"].replace("minecraft:", ""),
            "processors": e["processors"]}


def shape(e):
    """What of an element the layout sees, the same for both formats."""
    if e["type"] == "list":
        return [shape(x) for x in e["elements"]]
    return [e["type"], e.get("location")]


def canon(path):
    """convert118.canon, block data apart from loot tables left out: 26.x stores banners and signs another way, and
    Mojang changed none of them."""
    c = convert118.canon(path)
    blocks = []
    for b in c["blocks"]:
        pos, state, data = json.loads(b)
        blocks.append([pos, state, (data or {}).get("LootTable")])
    c["blocks"] = blocks
    return c


def main(argv):
    v18, v26, out_root = argv[1], argv[2], argv[3]
    dest_root = os.path.join(out_root, "structures", "v26_3")
    if os.path.isdir(dest_root):
        shutil.rmtree(dest_root)
    tmp = tempfile.mkdtemp()
    pools = {}
    try:
        for kind in KINDS:
            convert.kind = kind
            for p in sorted(glob.glob(os.path.join(v26, "structure", kind, "**", "*.nbt"), recursive=True)):
                rel = os.path.relpath(p, os.path.join(v26, "structure", kind)).replace("\\", "/")
                classic(p, os.path.join(tmp, "in", kind, rel))
                convert.convert_template(os.path.join(tmp, "in", kind, rel), rel, os.path.join(tmp, "26", kind))
                old = os.path.join(v18, "structures", kind, rel)
                if os.path.exists(old):
                    convert.convert_template(old, rel, os.path.join(tmp, "18", kind))
                    if canon(os.path.join(tmp, "18", kind, rel)) == canon(os.path.join(tmp, "26", kind, rel)):
                        continue
                dest = os.path.join(dest_root, kind, rel)
                os.makedirs(os.path.dirname(dest), exist_ok=True)
                shutil.copyfile(os.path.join(tmp, "26", kind, rel), dest)
                print("changed", kind + "/" + rel)

            mine = json.load(open(os.path.join(out_root, "structures", kind, "pools.json")))
            root = os.path.join(v26, "worldgen", "template_pool")
            for p in sorted(glob.glob(os.path.join(root, kind, "**", "*.json"), recursive=True)):
                name = os.path.relpath(p, root).replace("\\", "/")[:-5]
                src = json.load(open(p))
                new = [{"element": element(e["element"]), "weight": e["weight"]} for e in src["elements"]]
                old = mine.get(name)
                fallback = src["fallback"].replace("minecraft:", "")
                if old and fallback == old["fallback"] and [(shape(e["element"]), e["weight"]) for e in new] \
                        == [(shape(e["element"]), e["weight"]) for e in old["elements"]]:
                    continue
                for e in new:
                    if e["element"].get("processors", {"processors": []}) != {"processors": []}:
                        raise SystemExit("a changed pool with processors, which this does not convert: " + name)
                    if e["element"]["type"] == "single":
                        e["element"]["processors"] = []
                    elif e["element"]["type"] != "empty":
                        raise SystemExit("a changed pool with a list or feature, which this does not convert: " + name)
                if old:
                    # Numbered after the older elements (ModernPools.loadFile): pieces are saved by that number, and
                    # Wild Update Backport finds its allays' cage by it.
                    known = [shape(e["element"]) for e in old["elements"]]
                    for e in new:
                        if shape(e["element"]) not in known:
                            e["added"] = True
                pools[name] = {"fallback": fallback, "projection": "rigid", "elements": new}
                print("pool", name)
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    json.dump(pools, open(os.path.join(dest_root, "pools.json"), "w", newline="\n"), indent=1, sort_keys=True)
    print("unmapped", dict(convert.unmapped))
    print("skipped entities", dict(convert.skipped_entities))


if __name__ == "__main__":
    main(sys.argv)

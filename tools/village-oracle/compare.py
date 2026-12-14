"""Compares two piece lists, VillageOracle263's and LayoutSelfTest's dump of a world (LAYOUT_DUMP).

usage: compare.py <26.3's file> <ours> [names of starts to print, e.g. village_taiga]

Per structure: starts in both, starts with every piece the same, pieces the same, and the rest by what differs.
"""
import collections
import sys


def read(path):
    out = {}
    cur = None
    for line in open(path):
        f = line.rstrip("\r\n").split(" ")
        if f[0] == "S":
            cur = out.setdefault((int(f[3]), int(f[4])), (f[1], []))[1]
        else:
            cur.append(f[1:])
    return out


def main(argv):
    van, our = read(argv[1]), read(argv[2])
    t = collections.defaultdict(collections.Counter)
    for key in sorted(set(van) | set(our)):
        if key not in van or key not in our or van[key][0] != our[key][0]:
            t[(van.get(key) or our[key])[0]]["start: 26.3 %s, ours %s" % (van.get(key, ("none",))[0], our.get(key, ("none",))[0])] += 1
            continue
        kind, a = van[key]
        b = our[key][1]
        c = t[kind]
        c["starts in both"] += 1
        c["pieces in 26.3"] += len(a)
        c["pieces ours"] += len(b)
        same = [i for i in range(min(len(a), len(b))) if a[i] == b[i]]
        c["pieces the same, in turn"] += len(same)
        if len(same) == len(a) == len(b):
            c["starts the same"] += 1
            continue
        flat = [i for i in range(min(len(a), len(b))) if a[i][:3] + a[i][4:6] + a[i][7:9] + a[i][10:11]
                == b[i][:3] + b[i][4:6] + b[i][7:9] + b[i][10:11]]
        if len(flat) == len(a) == len(b):
            c["starts the same but for heights"] += 1
            for i in range(len(a)):
                if i not in same:
                    d = int(b[i][3]) - int(a[i][3])
                    c["piece off by %+d in height" % d if d else "piece with another box height or junction"] += 1
        else:
            first = min(set(range(len(a) + 1)) - set(flat))
            c["starts laid out otherwise"] += 1
            print(kind, key, "pieces", len(a), len(b), "first other piece", first, a[first] if first < len(a) else None,
                  b[first] if first < len(b) else None)
    for kind in sorted(t):
        print(kind)
        for k, v in t[kind].items():
            print("   %6d %s" % (v, k))


if __name__ == "__main__":
    main(sys.argv)

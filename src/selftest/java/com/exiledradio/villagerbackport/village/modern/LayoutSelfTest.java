package com.exiledradio.villagerbackport.village.modern;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.selftest.Check;
import com.exiledradio.villagerbackport.selftest.SelfTest;

import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;

/**
 * Villages and outposts are laid out as 26.3 lays them out: every piece, its turn, place, box, ground level and
 * junctions, against what Mojang's own code gave for the same seeds and chunks (tools/village-oracle wrote the
 * fixture, "hills" mode). 1.14's layout, on 1.12.2's terrain, is what it was. A village saved part-built keeps the
 * pieces, templates and pools it was laid out with.
 */
public final class LayoutSelfTest implements SelfTest {

    private static final String FIXTURE = "/com/exiledradio/villagerbackport/selftest/village-layouts-26.3.txt.gz";

    /** The sum of the 1.14 layouts of the fixture's starts, from the code before 26.3's layout was added (d45e614). */
    private static final long LAYOUTS_114 = 3991563136L;

    @Override
    public String name() {
        return "layout";
    }

    /** One start of the fixture or of a dump. */
    private static final class Start {
        String kind;
        long seed;
        int x;
        int z;
        final List<String> pieces = new ArrayList<String>();
    }

    /** The oracle's made-up ground. */
    private static int hills(int x, int z) {
        return 70 + Math.floorMod(x, 48) / 6 + Math.floorMod(z, 64) / 7 + (Math.floorMod(x * 7 + z * 13, 5) == 0 ? 1 : 0);
    }

    @Override
    public void run(Check c) throws Exception {
        World world = FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
        List<Start> fixture = fixture();
        c.ok(fixture.size() >= 90, "fixture starts: " + fixture.size());

        Map<String, int[]> totals = new TreeMap<String, int[]>();
        CRC32 old = new CRC32();
        for (Start s : fixture) {
            List<StructureComponent> ours = lay(s.kind, s.seed, s.x, s.z, Layout.V26_3);
            List<String> lines = lines(ours);
            int same = 0;
            int first = -1;
            for (int i = 0; i < Math.max(lines.size(), s.pieces.size()); i++) {
                boolean eq = i < lines.size() && i < s.pieces.size() && lines.get(i).equals(s.pieces.get(i));
                if (eq) {
                    same++;
                } else if (first < 0) {
                    first = i;
                }
            }
            int[] t = totals.computeIfAbsent(s.kind, k -> new int[4]);
            t[0]++;
            t[1] += first < 0 ? 1 : 0;
            t[2] += s.pieces.size();
            t[3] += same;
            c.ok(first < 0, s.kind + " seed " + s.seed + " chunk " + s.x + ", " + s.z + ": piece " + first + " is "
                    + (first >= 0 && first < lines.size() ? lines.get(first) : "none") + ", 26.3's "
                    + (first >= 0 && first < s.pieces.size() ? s.pieces.get(first) : "none"));

            for (String line : lines(lay(s.kind, s.seed, s.x, s.z, Layout.V1_14))) {
                old.update(line.getBytes(StandardCharsets.UTF_8));
            }
            if (s == fixture.get(0) || s.kind.equals("pillager_outpost") && t[0] == 1) {
                saved(c, world, ours, Layout.V26_3);
                saved(c, world, lay(s.kind, s.seed, s.x, s.z, Layout.V1_14), Layout.V1_14);
            }
        }
        c.eq(6, totals.size(), "structures compared");
        for (Map.Entry<String, int[]> e : totals.entrySet()) {
            int[] t = e.getValue();
            VillagerBackport.LOGGER.info("SELFTEST layout {}: {} of {} starts and {} of {} pieces as 26.3's", e.getKey(), t[1], t[0],
                    t[3], t[2]);
        }
        if (!Loader.isModLoaded("wildupdatebackport")) {
            // It adds its allay cage to 1.14's outposts.
            c.eq(LAYOUTS_114, old.getValue(), "1.14's layouts are unchanged");
        }

        // Indexes saved before 26.3's pools came in.
        String features = "pillager_outpost/features";
        c.eq("pillager_outpost/feature_logs", location(piece(world, features, 2, true, false)), "an outpost saved under 1.18.2 keeps its logs");
        c.eq("pillager_outpost/feature_logs", location(piece(world, features, 2, false, false)), "an outpost saved under 1.14 keeps its logs");
        c.eq("pillager_outpost/feature_logs", location(piece(world, features, 2, true, true)), "26.3's logs, numbered as before");
        // Wild Update Backport adds the cage to the older pool at this number, and spawns its allays by it.
        c.eq("pillager_outpost/feature_cage_with_allays", location(piece(world, features, 7, true, true)), "26.3's allay cage");
        c.eq("pillager_outpost/feature_cage_with_allays", name(ModernPools.get(features, Layout.V26_3).expanded.get(2)),
                "the cage's turn in 26.3's draws");
        c.ok(ModernPools.get("village/desert/camel") == null && ModernPools.get("village/desert/camel", Layout.V26_3) != null,
                "only 26.3's desert villages have the camel's pool");

        dump(world);
        load(world);
    }

    private static List<StructureComponent> lay(String kind, long seed, int x, int z, Layout layout) {
        List<StructureComponent> out = new ArrayList<StructureComponent>();
        boolean outpost = kind.equals("pillager_outpost");
        String pool = outpost ? "pillager_outpost/base_plates" : "village/" + kind.substring("village_".length()) + "/town_centers";
        Random random = ModernVillageStart.largeFeatureRandom(seed, x, z);
        new ModernVillageStart.Assembler(LayoutSelfTest::hills, random, out, outpost ? 7 : 6, layout).assemble(pool, new BlockPos(x * 16, 0, z * 16));
        return out;
    }

    /** Written and read back, the pieces are the same, and say which layout they are. */
    private static void saved(Check c, World world, List<StructureComponent> pieces, Layout layout) {
        int same = 0;
        List<StructureComponent> back = new ArrayList<StructureComponent>();
        for (StructureComponent p : pieces) {
            NBTTagCompound tag = p.createStructureBaseNBT();
            same += Layout.read(tag) == layout ? 1 : 0;
            ModernVillagePiece q = new ModernVillagePiece();
            q.readStructureBaseNBT(world, tag);
            back.add(q);
        }
        c.eq(pieces.size(), same, layout + " pieces say so when saved");
        c.eq(lines(pieces), lines(back), layout + " pieces saved and read back");
    }

    /** A piece as it lies in a save, read. */
    private static ModernVillagePiece piece(World world, String pool, int element, boolean modern, boolean v263) {
        NBTTagCompound tag = new ModernVillagePiece(ModernPools.get(pool).distinct.get(0), BlockPos.ORIGIN, 1, Rotation.NONE,
                new StructureBoundingBox(0, 0, 0, 1, 1, 1), Layout.V1_14).createStructureBaseNBT();
        tag.setInteger("Element", element);
        if (modern) {
            tag.setBoolean("Modern", true);
        }
        if (v263) {
            tag.setString("Layout", "26.3");
        }
        ModernVillagePiece out = new ModernVillagePiece();
        out.readStructureBaseNBT(world, tag);
        return out;
    }

    private static String location(ModernVillagePiece p) {
        return name(p.element());
    }

    private static String name(ModernPools.Element e) {
        if (e instanceof ModernPools.SingleElement) {
            return ((ModernPools.SingleElement) e).location;
        }
        if (e instanceof ModernPools.ListElement) {
            return "list:" + name(((ModernPools.ListElement) e).elements.get(0));
        }
        return e instanceof ModernPools.FeatureElement ? "feature" : "empty";
    }

    /** The oracle's line for each piece, without its leading P. */
    private static List<String> lines(List<StructureComponent> pieces) {
        List<String> out = new ArrayList<String>();
        for (StructureComponent c : pieces) {
            if (!(c instanceof ModernVillagePiece)) {
                // Another mod's building beside the village (ModVillagePieces).
                continue;
            }
            ModernVillagePiece p = (ModernVillagePiece) c;
            StructureBoundingBox b = p.getBoundingBox();
            StringBuilder j = new StringBuilder();
            int[] junctions = p.junctions();
            for (int i = 0; i < junctions.length; i += 3) {
                j.append(i == 0 ? "" : ";").append(junctions[i]).append(',').append(junctions[i + 1]).append(',').append(junctions[i + 2]);
            }
            out.add(name(p.element()) + " " + p.rotation().name() + " " + p.pos().getX() + " " + p.pos().getY() + " " + p.pos().getZ()
                    + " " + b.minX + " " + b.minY + " " + b.minZ + " " + b.maxX + " " + b.maxY + " " + b.maxZ + " "
                    + p.groundLevelDelta() + " " + j);
        }
        return out;
    }

    private static List<Start> fixture() throws IOException {
        List<Start> out = new ArrayList<Start>();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                new GZIPInputStream(LayoutSelfTest.class.getResourceAsStream(FIXTURE)), StandardCharsets.UTF_8))) {
            for (String line = in.readLine(); line != null; line = in.readLine()) {
                if (line.startsWith("S ")) {
                    String[] f = line.split(" ");
                    Start s = new Start();
                    s.kind = f[1];
                    s.seed = Long.parseLong(f[2]);
                    s.x = Integer.parseInt(f[3]);
                    s.z = Integer.parseInt(f[4]);
                    out.add(s);
                } else {
                    out.get(out.size() - 1).pieces.add(line.substring(2));
                }
            }
        }
        return out;
    }

    /**
     * With LAYOUT_DUMP=file and LAYOUT_RADIUS=chunks set: every village and outpost really starting near 0, 0 in this
     * world, in the oracle's format, to compare with its "world" mode. For a world with Caves and Cliffs' terrain.
     */
    private static void dump(World world) throws IOException {
        String file = System.getenv("LAYOUT_DUMP");
        if (file == null) {
            return;
        }
        int r = Integer.parseInt(System.getenv("LAYOUT_RADIUS"));
        MapGenModernVillage villages = MapGenModernVillage.of(world);
        MapGenOutpost outposts = MapGenOutpost.of(world);
        try (PrintWriter out = new PrintWriter(new File(file), "UTF-8")) {
            for (int pass = 0; pass < 2; pass++) {
                for (int x = -r; x <= r; x++) {
                    for (int z = -r; z <= r; z++) {
                        String kind;
                        List<StructureComponent> pieces;
                        if (pass == 0) {
                            if (villages == null || !villages.placement().isCandidate(world.getSeed(), x, z)) {
                                continue;
                            }
                            ModernVillageStart.Type type = villages.startTypeAt(world, x, z);
                            if (type == null) {
                                continue;
                            }
                            kind = VillageLocate.id(type).substring("minecraft:".length());
                            pieces = villages.getStructureStart(x, z).getComponents();
                        } else {
                            if (outposts == null || !outposts.startsAt(world, x, z)) {
                                continue;
                            }
                            kind = "pillager_outpost";
                            pieces = outposts.getStructureStart(x, z).getComponents();
                        }
                        out.println("S " + kind + " " + world.getSeed() + " " + x + " " + z);
                        for (String line : lines(pieces)) {
                            out.println("P " + line);
                        }
                    }
                }
            }
        }
        VillagerBackport.LOGGER.info("SELFTEST layout dump written to {}", file);
    }

    /**
     * With LAYOUT_LOAD="x0,z0,x1,z1" set: generates those chunks in order, and with LAYOUT_BLOCKS=file writes what
     * stands in all but the outermost of them. To check that a village half generated by an older version of the mod is
     * finished as that version would have: the same two loads, the second with either version, give the same file.
     */
    private static void load(World world) throws IOException {
        String range = System.getenv("LAYOUT_LOAD");
        if (range == null) {
            return;
        }
        String[] f = range.split(",");
        int x0 = Integer.parseInt(f[0]);
        int z0 = Integer.parseInt(f[1]);
        int x1 = Integer.parseInt(f[2]);
        int z1 = Integer.parseInt(f[3]);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                world.getChunk(x, z);
            }
        }
        String file = System.getenv("LAYOUT_BLOCKS");
        if (file != null) {
            try (PrintWriter out = new PrintWriter(new File(file), "UTF-8")) {
                for (int x = x0 + 1; x < x1; x++) {
                    for (int z = z0 + 1; z < z1; z++) {
                        for (int i = 0; i < 256; i++) {
                            StringBuilder b = new StringBuilder().append(x * 16 + (i & 15)).append(' ').append(z * 16 + (i >> 4));
                            for (int y = 50; y < 160; y++) {
                                b.append(' ').append(world.getBlockState(new BlockPos(x * 16 + (i & 15), y, z * 16 + (i >> 4))));
                            }
                            out.println(b);
                        }
                    }
                }
            }
        }
        Map<String, Integer> mobs = new TreeMap<String, Integer>();
        for (Entity e : world.loadedEntityList) {
            if (e.chunkCoordX >= x0 && e.chunkCoordX <= x1 && e.chunkCoordZ >= z0 && e.chunkCoordZ <= z1) {
                mobs.merge(String.valueOf(EntityList.getKey(e)), 1, Integer::sum);
            }
        }
        VillagerBackport.LOGGER.info("SELFTEST layout loaded {}, mobs {}", range, mobs);
    }
}

package com.exiledradio.villagerbackport.bamboo;

import com.exiledradio.backportcore.CoreConfig;
import com.exiledradio.backportcore.worldgen.BiomeWeights;
import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.selftest.Check;
import com.exiledradio.villagerbackport.selftest.SelfTest;

import net.minecraft.init.Biomes;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.layer.GenLayer;
import net.minecraft.world.gen.layer.GenLayerVoronoiZoom;
import net.minecraft.world.gen.layer.IntCache;
import net.minecraftforge.event.terraingen.WorldTypeEvent;

/**
 * Backport Core's {@code biomes.weights} line {@code villagerbackport:bamboo_jungle}, on both of the mod's maps: 1.14's
 * own layers ({@link Layers114.RareBiomeLarge}) and the filter over another mod's map. Weight 1 is the one-in-ten roll
 * alone (seed parity), 0 no bamboo jungle, 0.5 a subset of about half, 2 a superset of about twice.
 */
public final class BambooWeightSelfTest implements SelfTest {

    private static final int SIDE = 256;
    private static final long SEED = 12345L;

    @Override
    public String name() {
        return "bambooweights";
    }

    @Override
    public void run(Check c) {
        c.ok(BiomeWeights.registered(VillagerBackport.MOD_ID, "bamboo_jungle") != null, "bamboo_jungle is on Core's Biome Weights page");
        c.eq(1.0D, BiomeWeights.defaultWeight(VillagerBackport.MOD_ID, "bamboo_jungle"), "bamboo_jungle default weight");
        if (!c.ok(BambooContent.bambooJungle != null, "bamboo jungle registered")) {
            return;
        }
        String[] saved = CoreConfig.biomes.weights;
        try {
            layers114(c);
            filter(c);
        } finally {
            CoreConfig.biomes.weights = saved;
        }
    }

    /** 1.14's RareBiomeLargeLayer over a map of nothing but jungle. */
    private void layers114(Check c) {
        int[] w1 = rare(null), other = rare("othermod:bamboo_jungle=0"), w0 = rare("0"), half = rare("0.5"), twice = rare("2");
        int rarity = Math.max(1, ModConfig.bamboo.bambooJungleRarity);
        // The roll itself, as 1.14 makes it: seed parity at weight 1.
        GenLayer roll = new GenLayer(1001L) {
            @Override
            public int[] getInts(int x, int z, int w, int d) {
                int[] out = IntCache.getIntCache(w * d);
                for (int dz = 0; dz < d; dz++) {
                    for (int dx = 0; dx < w; dx++) {
                        initChunkSeed(x + dx, z + dz);
                        out[dx + dz * w] = nextInt(rarity) == 0 ? 1 : 0;
                    }
                }
                return out;
            }
        };
        roll.initWorldGenSeed(SEED);
        IntCache.resetIntCache();
        int[] expected = roll.getInts(-SIDE / 2, -SIDE / 2, SIDE, SIDE).clone();
        int bamboo = Biome.getIdForBiome(BambooContent.bambooJungle);
        int same = 0;
        for (int i = 0; i < SIDE * SIDE; i++) {
            same += (w1[i] == bamboo) == (expected[i] == 1) ? 1 : 0;
        }
        c.eq(SIDE * SIDE, same, "bamboo_jungle weight 1, 1.14's layers: 1.14's one-in-" + rarity + " roll on every cell");
        compare(c, "1.14's layers", w1, other, w0, half, twice, bamboo);
    }

    /** The filter over a map another mod built, here nothing but jungle. */
    private void filter(Check c) {
        int[] w1 = filtered(null), other = filtered("othermod:bamboo_jungle=0"), w0 = filtered("0"), half = filtered("0.5"),
                twice = filtered("2");
        compare(c, "filter", w1, other, w0, half, twice, Biome.getIdForBiome(BambooContent.bambooJungle));
    }

    private static void compare(Check c, String map, int[] w1, int[] other, int[] w0, int[] half, int[] twice, int bamboo) {
        int def = 0, otherSame = 0, zero = 0, h = 0, notSubset = 0, t = 0, notSuperset = 0;
        for (int i = 0; i < SIDE * SIDE; i++) {
            boolean d = w1[i] == bamboo;
            def += d ? 1 : 0;
            otherSame += d == (other[i] == bamboo) ? 1 : 0;
            zero += w0[i] == bamboo ? 1 : 0;
            if (half[i] == bamboo) {
                h++;
                notSubset += d ? 0 : 1;
            }
            t += twice[i] == bamboo ? 1 : 0;
            notSuperset += d && twice[i] != bamboo ? 1 : 0;
        }
        VillagerBackport.LOGGER.info("SELFTEST bamboo_jungle ({}) over {} jungle cells: w1 {} w0 {} w0.5 {} w2 {}", map, SIDE * SIDE,
                def, zero, h, t);
        c.ok(def > SIDE * SIDE / 40 && def < SIDE * SIDE / 3, "bamboo_jungle weight 1 (" + map + "): some jungle (" + def + ")");
        c.eq(SIDE * SIDE, otherSame, "bamboo_jungle (" + map + "): another mod's line leaves the map");
        c.eq(0, zero, "bamboo_jungle weight 0 (" + map + "): none");
        c.eq(0, notSubset, "bamboo_jungle weight 0.5 (" + map + "): only default cells");
        c.ok(h > def * 0.3D && h < def * 0.7D, "bamboo_jungle weight 0.5 (" + map + "): about half (" + h + " of " + def + ")");
        c.eq(0, notSuperset, "bamboo_jungle weight 2 (" + map + "): every default cell");
        c.ok(t > def * 1.5D && t < def * 2.6D, "bamboo_jungle weight 2 (" + map + "): about twice (" + t + " of " + def + ")");
    }

    private static void weight(String weight) {
        CoreConfig.biomes.weights = weight == null ? new String[0]
                : new String[] {weight.contains(":") ? weight : VillagerBackport.MOD_ID + ":bamboo_jungle=" + weight};
    }

    private static int[] rare(String weight) {
        weight(weight);
        GenLayer layer = new Layers114.RareBiomeLarge(1001L, jungle(), BambooContent.bambooJungle,
                ModConfig.bamboo.bambooJungleRarity);
        layer.initWorldGenSeed(SEED);
        IntCache.resetIntCache();
        int[] out = layer.getInts(-SIDE / 2, -SIDE / 2, SIDE, SIDE).clone();
        IntCache.resetIntCache();
        return out;
    }

    private static int[] filtered(String weight) {
        weight(weight);
        GenLayer jungle = jungle();
        // Not vanilla's map (no river mix), so the filter runs.
        WorldTypeEvent.InitBiomeGens event = new WorldTypeEvent.InitBiomeGens(WorldType.DEFAULT, SEED,
                new GenLayer[] {jungle, new GenLayerVoronoiZoom(10L, jungle), jungle});
        BambooJungleLayers.onInitBiomeGens(event);
        IntCache.resetIntCache();
        // The marked regions are 256 blocks (64 cells) wide: a wide square, read at every eighth cell, holds many.
        int[] out = new int[SIDE * SIDE];
        int[] a = event.getNewBiomeGens()[0].getInts(-SIDE * 4, -SIDE * 4, SIDE * 8, SIDE * 8);
        for (int z = 0; z < SIDE; z++) {
            for (int x = 0; x < SIDE; x++) {
                out[x + z * SIDE] = a[(x * 8) + (z * 8) * SIDE * 8];
            }
        }
        IntCache.resetIntCache();
        return out;
    }

    private static GenLayer jungle() {
        return new GenLayer(0L) {
            @Override
            public int[] getInts(int x, int z, int w, int d) {
                int[] out = IntCache.getIntCache(w * d);
                java.util.Arrays.fill(out, Biome.getIdForBiome(Biomes.JUNGLE));
                return out;
            }
        };
    }
}

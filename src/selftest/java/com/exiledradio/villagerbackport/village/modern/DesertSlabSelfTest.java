package com.exiledradio.villagerbackport.village.modern;

import com.exiledradio.backportcore.locate.LocateChecks;
import com.exiledradio.backportcore.locate.StructureLocate;
import com.exiledradio.villagerbackport.selftest.Check;
import com.exiledradio.villagerbackport.selftest.SelfTest;

import net.minecraft.block.Block;
import net.minecraft.block.BlockStoneSlab;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.io.File;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Desert villages' sandstone slabs (tester report: they came out as smooth stone slabs). The converter wrote
 * 1.12.2's sandstone slab as {@code variant=sand}; the value is {@code sandstone}, so the stand-in fell back to
 * smooth stone. Checks every template's stand-in properties parse, then counts the slabs in a generated
 * desert village. {@code -Pselftest=desertslab}.
 */
public final class DesertSlabSelfTest implements SelfTest {

    @Override
    public String name() {
        return "desertslab";
    }

    @Override
    public void run(Check check) throws Exception {

        // Every template: each converted 1.12.2 property the stand-in block has must parse.
        URL root = ModernTemplate.class.getResource("/assets/villagerbackport/structures");
        List<String> locations = new ArrayList<String>();
        if (root != null && "file".equals(root.getProtocol())) {
            File dir = new File(root.toURI());
            walk(dir, dir, locations);
        } else if (root != null && "jar".equals(root.getProtocol())) {
            // FG2's runServer runs from the built jar.
            String prefix = "assets/villagerbackport/structures/";
            java.util.jar.JarFile jar = ((java.net.JarURLConnection) root.openConnection()).getJarFile();
            for (java.util.Enumeration<java.util.jar.JarEntry> e = jar.entries(); e.hasMoreElements(); ) {
                String name = e.nextElement().getName();
                if (name.startsWith(prefix) && name.endsWith(".nbt")) {
                    locations.add(name.substring(prefix.length(), name.length() - ".nbt".length()));
                }
            }
        }
        check.ok(locations.size() > 100, "found the templates: " + locations.size());
        List<String> bad = new ArrayList<String>();
        int sandstoneSlabs = 0;
        for (String location : locations) {
            ModernTemplate template = ModernTemplate.get(location, Layout.V1_14);
            for (ModernTemplate.PaletteEntry entry : template.palette) {
                if (entry.names.length == 0) {
                    continue;
                }
                Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(entry.names[0]));
                if (block == null || block == Blocks.AIR && !"minecraft:air".equals(entry.names[0])) {
                    continue;
                }
                for (String key : entry.props.getKeySet()) {
                    IProperty<?> property = block.getBlockState().getProperty(key);
                    if (property != null && !property.parseValue(entry.props.getString(key)).isPresent()) {
                        bad.add(location + " " + entry.names[0] + " " + key + "=" + entry.props.getString(key) + " (was " + entry.source + ")");
                    }
                }
                if ("minecraft:sandstone_slab".equals(entry.source)) {
                    IBlockState state = entry.state();
                    sandstoneSlabs++;
                    check.ok(state != null && state.getPropertyKeys().contains(BlockStoneSlab.VARIANT)
                                    && state.getValue(BlockStoneSlab.VARIANT) == BlockStoneSlab.EnumType.SAND,
                            location + ": sandstone_slab is 1.12.2's sandstone slab: " + state);
                }
            }
        }
        check.ok(sandstoneSlabs > 0, "templates with sandstone slabs checked: " + sandstoneSlabs);
        check.ok(bad.isEmpty(), "every stand-in property parses (" + bad.size() + " bad): "
                + (bad.size() > 15 ? bad.subList(0, 15) : bad));

        // A generated desert village.
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        MapGenModernVillage villages = MapGenModernVillage.of(world);
        StructureLocate.Found found = StructureLocate.nearest(world, world.getSpawnPoint(), "minecraft:village_desert");
        if (!check.ok(villages != null && found != null, "locate finds a desert village: " + found)) {
            return;
        }
        int cx = found.pos.getX() >> 4;
        int cz = found.pos.getZ() >> 4;
        LocateChecks.generateAround(world, cx, cz, 0);
        StructureStart start = LocateChecks.savedStart(villages, cx, cz);
        if (!check.ok(start != null && start.isSizeableStructure(), "a desert village was laid out at " + found.pos)) {
            return;
        }
        StructureBoundingBox box = start.getBoundingBox();
        // Populate every chunk the village touches, and its neighbors, so each piece is placed.
        for (int x = (box.minX >> 4) - 1; x <= (box.maxX >> 4) + 1; x++) {
            for (int z = (box.minZ >> 4) - 1; z <= (box.maxZ >> 4) + 1; z++) {
                world.getChunk(x, z);
            }
        }
        Map<String, Integer> counts = new TreeMap<String, Integer>();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = box.minX; x <= box.maxX; x++) {
            for (int z = box.minZ; z <= box.maxZ; z++) {
                for (int y = Math.max(0, box.minY); y <= Math.min(255, box.maxY); y++) {
                    IBlockState state = world.getBlockState(pos.setPos(x, y, z));
                    Block block = state.getBlock();
                    String name = String.valueOf(block.getRegistryName());
                    if (block == Blocks.STONE_SLAB || block == Blocks.DOUBLE_STONE_SLAB) {
                        name += "[" + state.getValue(BlockStoneSlab.VARIANT).getName() + "]";
                    } else if (!name.contains("slab")) {
                        continue;
                    }
                    Integer n = counts.get(name);
                    counts.put(name, n == null ? 1 : n + 1);
                }
            }
        }
        com.exiledradio.villagerbackport.VillagerBackport.LOGGER.info("DESERTSLAB village at {} box {} slabs {}", found.pos, box, counts);
        Integer smoothStone = counts.get("minecraft:stone_slab[stone]");
        check.ok(smoothStone == null, "no smooth stone half slabs in the desert village: " + counts);
        check.ok(counts.containsKey("minecraft:stone_slab[sandstone]") || counts.containsKey("villagerbackport:smooth_sandstone_slab"),
                "the desert village has sandstone slabs: " + counts);
    }

    private static void walk(File base, File dir, List<String> out) {
        File[] files = dir.listFiles();
        if (files == null) {
            return;
        }
        for (File f : files) {
            if (f.isDirectory()) {
                walk(base, f, out);
            } else if (f.getName().endsWith(".nbt")) {
                String rel = base.toURI().relativize(f.toURI()).getPath();
                out.add(rel.substring(0, rel.length() - ".nbt".length()));
            }
        }
    }
}

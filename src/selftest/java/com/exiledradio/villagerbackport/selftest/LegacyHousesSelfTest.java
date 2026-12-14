package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.village.LegacyHouseWorkstations;

import net.minecraft.block.Block;
import net.minecraft.block.BlockDoor;
import net.minecraft.block.properties.IProperty;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.pathfinding.Path;
import net.minecraft.pathfinding.PathPoint;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraft.world.gen.structure.StructureVillagePieces;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * The workstations in 1.12.2's own village houses. Every house is built by 1.12.2's code in all four rotations, in
 * each of the four village materials, lived-in and abandoned, whole and cut by chunk borders. Each workstation must
 * stand at its spot, face a cell people can stand in, and close off nothing that could be walked to before. The
 * lectern stands beside the crafting table and faces the room. Then whole 1.12.2 villages, until a library of each
 * rotation has been checked.
 */
public final class LegacyHousesSelfTest implements SelfTest {

    private static final BlockPos AT = new BlockPos(7000, 150, 7000);

    @Override
    public String name() {
        return "legacyhouses";
    }

    /** One house to build: its size, where its inside is entered, and where its workstations belong. */
    private static final class House {
        final String name;
        final int[] size;
        final int[] entry;
        final int[][] spots;

        House(String name, int[] size, int[] entry, int[]... spots) {
            this.name = name;
            this.size = size;
            this.entry = entry;
            this.spots = spots;
        }
    }

    private static int[] at(int... xyz) {
        return xyz;
    }

    private static final House[] HOUSES = {
            new House("House1", at(9, 9, 6), at(1, 1), at(6, 1, 1)),
            new House("House2", at(10, 6, 7), at(7, 1), at(7, 1, 3), at(8, 1, 3), at(9, 1, 3)),
            new House("Hall", at(9, 7, 11), at(2, 1), at(7, 1, 4)),
            new House("Church", at(5, 12, 9), at(2, 1), at(1, 1, 2)),
            new House("House3", at(9, 7, 12), at(2, 1), at(5, 1, 9)),
            new House("House4Garden", at(5, 6, 5), at(2, 1), at(1, 1, 3)),
            new House("House4Garden ladder", at(5, 6, 5), at(2, 1), at(1, 1, 3)),
            new House("WoodHut 0", at(4, 6, 5), at(1, 1), at(2, 1, 3)),
            new House("WoodHut 1", at(4, 6, 5), at(1, 1), at(2, 1, 3)),
            new House("WoodHut 2", at(4, 6, 5), at(1, 1), at(1, 1, 3)),
    };

    /** A start holding one building. */
    private static final class Single extends StructureStart {
        Single(StructureComponent piece) {
            this.components.add(piece);
            updateBoundingBox();
        }
    }

    @Override
    public void run(Check c) throws Exception {
        WorldServer world = DimensionManager.getWorld(0);
        for (int dx = -32; dx <= 48; dx += 16) {
            for (int dz = -32; dz <= 48; dz += 16) {
                world.getChunk(AT.add(dx, 0, dz));
            }
        }
        for (House house : HOUSES) {
            c.section(house.name);
            for (EnumFacing facing : EnumFacing.HORIZONTALS) {
                for (int type = 0; type < 4; type++) {
                    for (int way = 0; way < 4; way++) {
                        house(c, world, house, facing, type, (way & 1) != 0, (way & 2) != 0);
                    }
                }
            }
        }
        clear(world);
        c.section("1.12.2 villages");
        villages(c, world);
    }

    private static StructureComponent build(WorldServer world, House house, EnumFacing facing, int type, boolean zombie) throws Exception {
        StructureVillagePieces.Start start = new StructureVillagePieces.Start(world.getBiomeProvider(), 0, new Random(1),
                AT.getX(), AT.getZ(), new ArrayList<StructureVillagePieces.PieceWeight>(), 0);
        set(StructureVillagePieces.Village.class, start, type, "structureType", "field_189928_h");
        set(StructureVillagePieces.Village.class, start, zombie, "isZombieInfested", "field_189929_i");
        StructureBoundingBox box = StructureBoundingBox.getComponentToAddBoundingBox(AT.getX(), AT.getY(), AT.getZ(), 0, 0, 0,
                house.size[0], house.size[1], house.size[2], facing);
        Random random = new Random(1);
        switch (house.name) {
            case "House1":
                return new StructureVillagePieces.House1(start, 0, random, box, facing);
            case "House2":
                return new StructureVillagePieces.House2(start, 0, random, box, facing);
            case "Hall":
                return new StructureVillagePieces.Hall(start, 0, random, box, facing);
            case "Church":
                return new StructureVillagePieces.Church(start, 0, random, box, facing);
            case "House3":
                return new StructureVillagePieces.House3(start, 0, random, box, facing);
            default:
        }
        boolean garden = house.name.startsWith("House4Garden");
        for (int tries = 0; tries < 1000; tries++) {
            StructureComponent piece = garden ? new StructureVillagePieces.House4Garden(start, 0, random, box, facing)
                    : new StructureVillagePieces.WoodHut(start, 0, random, box, facing);
            net.minecraft.nbt.NBTTagCompound saved = piece.createStructureBaseNBT();
            if (garden ? saved.getBoolean("Terrace") == house.name.endsWith("ladder") : house.name.endsWith(" " + saved.getInteger("T"))) {
                return piece;
            }
        }
        throw new IllegalStateException(house.name);
    }

    private static void house(Check c, WorldServer world, House house, EnumFacing facing, int type, boolean zombie, boolean cut) throws Exception {
        String what = house.name + " facing " + facing + " type " + type + (zombie ? " zombie" : "") + (cut ? " cut" : "");
        clear(world);
        StructureComponent piece = build(world, house, facing, type, zombie);
        StructureStart start = new Single(piece);
        StructureBoundingBox box = piece.getBoundingBox();
        List<StructureBoundingBox> areas = new ArrayList<StructureBoundingBox>();
        if (cut) {
            // As chunks place it: a quarter at a time, the workstations of each before the next.
            int x = (box.minX + box.maxX) / 2;
            int z = (box.minZ + box.maxZ) / 2;
            areas.add(new StructureBoundingBox(x + 1, 1, z + 1, x + 16, 255, z + 16));
            areas.add(new StructureBoundingBox(x - 15, 1, z - 15, x, 255, z));
            areas.add(new StructureBoundingBox(x + 1, 1, z - 15, x + 16, 255, z));
            areas.add(new StructureBoundingBox(x - 15, 1, z + 1, x, 255, z + 16));
        } else {
            areas.add(new StructureBoundingBox(box.minX - 2, 1, box.minZ - 2, box.maxX + 2, 255, box.maxZ + 2));
        }

        Map<BlockPos, IBlockState> added = new LinkedHashMap<BlockPos, IBlockState>();
        Map<BlockPos, IBlockState> replaced = new LinkedHashMap<BlockPos, IBlockState>();
        for (StructureBoundingBox area : areas) {
            piece.addComponentParts(world, new Random(2), area);
            Map<BlockPos, IBlockState> before = snapshot(world, piece);
            world.rand.setSeed(5L);
            LegacyHouseWorkstations.furnish(world, start, area);
            c.eq(seeded(5L), world.rand.nextLong(), what + ": the world's random is not drawn from");
            for (Map.Entry<BlockPos, IBlockState> cell : before.entrySet()) {
                IBlockState now = world.getBlockState(cell.getKey());
                if (now != cell.getValue()) {
                    added.put(cell.getKey(), now);
                    replaced.put(cell.getKey(), cell.getValue());
                }
            }
        }
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(AT).grow(40))) {
            if (!(entity instanceof EntityPlayer)) {
                world.removeEntityDangerously(entity);
            }
        }

        Set<BlockPos> expected = new HashSet<BlockPos>();
        for (int[] spot : house.spots) {
            expected.add(local(piece, spot[0], spot[1], spot[2]));
        }
        if (!c.eq(expected, added.keySet(), what + ": workstations at their spots")) {
            return;
        }
        for (Map.Entry<BlockPos, IBlockState> old : replaced.entrySet()) {
            c.ok(old.getValue().getBlock() == Blocks.AIR, what + ": stands in empty space, not over " + old.getValue());
        }
        Set<BlockPos> after = reach(world, piece, house.entry);
        for (Map.Entry<BlockPos, IBlockState> station : added.entrySet()) {
            EnumFacing face = facing(station.getValue());
            if (face != null && face.getAxis().isHorizontal()) {
                c.ok(after.contains(station.getKey().offset(face)), what + ": " + station.getValue() + " faces a cell one can stand in");
            }
            boolean near = false;
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                near |= after.contains(station.getKey().offset(side));
            }
            c.ok(near, what + ": " + station.getValue() + " can be reached");
        }
        for (BlockPos pos : added.keySet()) {
            world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
        }
        Set<BlockPos> open = reach(world, piece, house.entry);
        open.removeAll(added.keySet());
        c.eq(open, after, what + ": nothing is closed off");
        for (Map.Entry<BlockPos, IBlockState> station : added.entrySet()) {
            world.setBlockState(station.getKey(), station.getValue(), 2);
        }
        if (house.name.equals("House1")) {
            library(c, world, piece, what);
        }
    }

    /** The lectern: beside the crafting table, along the same wall, facing the room, and a villager at the door can walk to it. */
    private static void library(Check c, WorldServer world, StructureComponent piece, String what) {
        EnumFacing inward = piece.getCoordBaseMode();
        BlockPos at = local(piece, 6, 1, 1);
        IBlockState state = world.getBlockState(at);
        c.eq("villagerbackport:lectern", String.valueOf(state.getBlock().getRegistryName()), what + ": lectern");
        c.eq(inward, facing(state), what + ": the lectern faces the room");
        BlockPos table = local(piece, 7, 1, 1);
        c.ok(world.getBlockState(table).getBlock() == Blocks.CRAFTING_TABLE && table.distanceSq(at) == 1,
                what + ": the lectern is beside the crafting table");
        BlockPos front = at.offset(inward);
        c.ok(world.isAirBlock(front) && world.isAirBlock(front.up()) && world.isAirBlock(at.up()), what + ": room to stand and read");

        BlockPos door = local(piece, 1, 1, 1);
        EntityVillager villager = new EntityVillager(world);
        villager.setPosition(door.getX() + 0.5D, door.getY(), door.getZ() + 0.5D);
        villager.onGround = true;
        Path path = villager.getNavigator().getPathToPos(front);
        PathPoint end = path == null ? null : path.getFinalPathPoint();
        c.ok(end != null && front.equals(new BlockPos(end.x, end.y, end.z)), what + ": a villager walks from the door to the lectern, got " + end);
    }

    /** Whole villages from 1.12.2's generator, a chunk at a time on real terrain, until each rotation has had a library. */
    private static void villages(Check c, WorldServer world) {
        Map<EnumFacing, Integer> libraries = new EnumMap<EnumFacing, Integer>(EnumFacing.class);
        int built = 0;
        for (int n = 0; n < 12 && libraries.size() < 4; n++) {
            BlockPos plains = world.getBiomeProvider().findBiomePosition(20000 + n * 1500, 20000, 600,
                    Arrays.asList(Biomes.PLAINS, Biomes.DESERT, Biomes.SAVANNA, Biomes.TAIGA), new Random(n));
            if (plains == null) {
                continue;
            }
            int cx = plains.getX() >> 4;
            int cz = plains.getZ() >> 4;
            StructureStart start = null;
            for (long seed = 0; seed < 400 && start == null; seed++) {
                StructureStart village = new MapGenVillage.Start(world, new Random(seed), cx, cz, 0);
                for (StructureComponent piece : village.getComponents()) {
                    if (piece instanceof StructureVillagePieces.House1 && !libraries.containsKey(piece.getCoordBaseMode())) {
                        start = village;
                    }
                }
            }
            if (!c.ok(start != null, "a village with a library at " + plains)) {
                continue;
            }
            built++;
            StructureBoundingBox box = start.getBoundingBox();
            for (int x = (box.minX >> 4) - 2; x <= (box.maxX >> 4) + 1; x++) {
                for (int z = (box.minZ >> 4) - 2; z <= (box.maxZ >> 4) + 1; z++) {
                    world.getChunk(x, z);
                }
            }
            for (int x = (box.minX >> 4) - 1; x <= box.maxX >> 4; x++) {
                for (int z = (box.minZ >> 4) - 1; z <= box.maxZ >> 4; z++) {
                    StructureBoundingBox area = new StructureBoundingBox((x << 4) + 8, 1, (z << 4) + 8, (x << 4) + 23, 255, (z << 4) + 23);
                    start.generateStructure(world, new Random(x * 31L + z), area);
                    start.notifyPostProcessAt(new ChunkPos(x, z));
                    LegacyHouseWorkstations.furnish(world, start, area);
                }
            }
            for (StructureComponent piece : start.getComponents()) {
                if (piece instanceof StructureVillagePieces.House1) {
                    String what = "library in village " + n + " facing " + piece.getCoordBaseMode() + " at " + piece.getBoundingBox();
                    VillagerBackport.LOGGER.info("SELFTEST {}", what);
                    library(c, world, piece, what);
                    Integer had = libraries.get(piece.getCoordBaseMode());
                    libraries.put(piece.getCoordBaseMode(), had == null ? 1 : had + 1);
                }
            }
        }
        VillagerBackport.LOGGER.info("SELFTEST {} villages, libraries by rotation {}", built, libraries);
        c.eq(4, libraries.size(), "a library of each rotation was generated: " + libraries);
    }

    private static long seeded(long seed) {
        return new Random(seed).nextLong();
    }

    private static void clear(WorldServer world) {
        // Every rotation's box starts at AT and reaches at most 12 blocks north or west of it.
        for (int x = -14; x <= 14; x++) {
            for (int z = -14; z <= 14; z++) {
                for (int y = -2; y < 16; y++) {
                    IBlockState wanted = y < 0 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState();
                    BlockPos pos = AT.add(x, y, z);
                    if (world.getBlockState(pos) != wanted) {
                        world.setBlockState(pos, wanted, 2 | 16);
                    }
                }
            }
        }
    }

    private static Map<BlockPos, IBlockState> snapshot(WorldServer world, StructureComponent piece) {
        Map<BlockPos, IBlockState> states = new LinkedHashMap<BlockPos, IBlockState>();
        StructureBoundingBox box = piece.getBoundingBox();
        for (BlockPos pos : BlockPos.getAllInBox(box.minX - 1, box.minY, box.minZ - 1, box.maxX + 1, box.maxY, box.maxZ + 1)) {
            states.put(pos, world.getBlockState(pos));
        }
        return states;
    }

    /** The floor cells of a house one can walk to from its entry without leaving it. */
    private static Set<BlockPos> reach(WorldServer world, StructureComponent piece, int[] entry) {
        StructureBoundingBox box = piece.getBoundingBox();
        Set<BlockPos> seen = new HashSet<BlockPos>();
        Deque<BlockPos> next = new ArrayDeque<BlockPos>();
        next.add(local(piece, entry[0], 1, entry[1]));
        while (!next.isEmpty()) {
            BlockPos pos = next.remove();
            if (!box.isVecInside(pos) || !passable(world, pos) || !passable(world, pos.up())
                    || !world.getBlockState(pos.down()).isSideSolid(world, pos.down(), EnumFacing.UP) || !seen.add(pos)) {
                continue;
            }
            for (EnumFacing side : EnumFacing.HORIZONTALS) {
                next.add(pos.offset(side));
            }
        }
        return seen;
    }

    private static boolean passable(WorldServer world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof BlockDoor
                || state.getCollisionBoundingBox(world, pos) == Block.NULL_AABB && !state.getMaterial().isLiquid();
    }

    private static EnumFacing facing(IBlockState state) {
        for (IProperty<?> property : state.getPropertyKeys()) {
            if (property.getName().equals("facing") && property.getValueClass() == EnumFacing.class) {
                return (EnumFacing) state.getValue(property);
            }
        }
        return null;
    }

    private static void set(Class<?> type, Object on, Object value, String... names) throws Exception {
        ReflectionHelper.findField(type, names).set(on, value);
    }

    /** 1.12.2's own mapping from building to world, {@code StructureComponent.getXWithOffset} and friends. */
    private static BlockPos local(StructureComponent piece, int x, int y, int z) {
        try {
            java.lang.reflect.Method mx = ReflectionHelper.findMethod(StructureComponent.class, "getXWithOffset", "func_74865_a", int.class, int.class);
            java.lang.reflect.Method my = ReflectionHelper.findMethod(StructureComponent.class, "getYWithOffset", "func_74862_a", int.class);
            java.lang.reflect.Method mz = ReflectionHelper.findMethod(StructureComponent.class, "getZWithOffset", "func_74873_b", int.class, int.class);
            return new BlockPos((Integer) mx.invoke(piece, x, z), (Integer) my.invoke(piece, y), (Integer) mz.invoke(piece, x, z));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}

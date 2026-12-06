package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.village.modern.ModernVillagePiece;

import net.minecraft.block.BlockLiquid;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A measurement: {@code -Pselftest=farmwater}. Finds up to FARM_N (20) villages, generates them, and for every
 * rigid farm piece counts its water sources, the ones with air or a flowable block beside or below ("exposed"),
 * and flowing water inside the farm's box grown by 3. Then gives every exposed source a block update (as a
 * farmer's harvest would) and ticks the world, and counts the flowing water again. Lines start FARMWATER.
 */
public final class FarmWaterBench {

    private static final int VILLAGES = System.getenv("FARM_N") == null ? 20 : Integer.parseInt(System.getenv("FARM_N"));
    private int ticks;

    public static void start() {
        MinecraftForge.EVENT_BUS.register(new FarmWaterBench());
    }

    static void log(String line) {
        VillagerBackport.LOGGER.info("FARMWATER " + line);
    }

    @SubscribeEvent
    public void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || ++this.ticks != 20) {
            return;
        }
        MinecraftServer server = FMLCommonHandler.instance().getMinecraftServerInstance();
        WorldServer world = server.getWorld(0);
        List<BlockPos> villages = new ArrayList<BlockPos>();
        for (int r = 0; r <= 8 && villages.size() < VILLAGES; r++) {
            for (int i = -r; i <= r && villages.size() < VILLAGES; i++) {
                for (int j = -r; j <= r && villages.size() < VILLAGES; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != r) {
                        continue;
                    }
                    BlockPos found = world.findNearestStructure("Village", new BlockPos(i * 700, 64, j * 700), false);
                    if (found == null) {
                        continue;
                    }
                    boolean dup = false;
                    for (BlockPos v : villages) {
                        dup |= v.distanceSq(found.getX(), v.getY(), found.getZ()) < 200 * 200;
                    }
                    if (!dup) {
                        villages.add(found);
                    }
                }
            }
        }
        int farms = 0, sources = 0, exposed = 0, flowing = 0, flowingAfter = 0;
        List<StructureBoundingBox> boxes = new ArrayList<StructureBoundingBox>();
        List<BlockPos> poked = new ArrayList<BlockPos>();
        for (BlockPos centre : villages) {
            StructureStart start = startAt(world, centre);
            if (start == null) {
                log("VILLAGE " + centre + " no start");
                continue;
            }
            StructureBoundingBox sb = start.getBoundingBox();
            for (int cx = (sb.minX >> 4) - 1; cx <= (sb.maxX >> 4) + 1; cx++) {
                for (int cz = (sb.minZ >> 4) - 1; cz <= (sb.maxZ >> 4) + 1; cz++) {
                    world.getChunk(cx, cz);
                }
            }
            int vf = 0, vs = 0, ve = 0, vfl = 0;
            for (StructureComponent c : start.getComponents()) {
                if (!(c instanceof ModernVillagePiece) || !((ModernVillagePiece) c).rigid() || !name(c).contains("farm")) {
                    continue;
                }
                StructureBoundingBox b = c.getBoundingBox();
                vf++;
                for (BlockPos p : BlockPos.getAllInBoxMutable(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)) {
                    IBlockState s = world.getBlockState(p);
                    if (s.getMaterial() == Material.WATER && s.getBlock() instanceof BlockLiquid && s.getValue(BlockLiquid.LEVEL) == 0) {
                        vs++;
                        if (open(world, p.down())) {
                            ve++;
                            poked.add(p.toImmutable());
                            continue;
                        }
                        for (EnumFacing f : EnumFacing.Plane.HORIZONTAL) {
                            if (open(world, p.offset(f))) {
                                ve++;
                                poked.add(p.toImmutable());
                                break;
                            }
                        }
                    }
                }
                StructureBoundingBox g = new StructureBoundingBox(b.minX - 3, b.minY - 3, b.minZ - 3, b.maxX + 3, b.maxY, b.maxZ + 3);
                boxes.add(g);
                vfl += countFlowing(world, g);
            }
            log("VILLAGE " + centre + " " + world.getBiome(centre).getRegistryName() + " farms=" + vf + " sources=" + vs
                    + " exposed=" + ve + " flowing=" + vfl);
            farms += vf;
            sources += vs;
            exposed += ve;
            flowing += vfl;
        }
        for (BlockPos p : poked) {
            for (EnumFacing f : EnumFacing.values()) {
                world.neighborChanged(p, world.getBlockState(p.offset(f)).getBlock(), p.offset(f));
            }
        }
        for (int t = 0; t < 200; t++) {
            world.tickUpdates(false);
        }
        for (StructureBoundingBox g : boxes) {
            flowingAfter += countFlowing(world, g);
        }
        log(String.format("TOTAL villages=%d farms=%d sources=%d exposed=%d flowing=%d flowingAfterPoke=%d",
                villages.size(), farms, sources, exposed, flowing, flowingAfter));
        server.initiateShutdown();
    }

    private static boolean open(WorldServer world, BlockPos p) {
        Material m = world.getBlockState(p).getMaterial();
        return !m.isLiquid() && !m.blocksMovement();
    }

    private static int countFlowing(WorldServer world, StructureBoundingBox g) {
        int n = 0;
        for (BlockPos p : BlockPos.getAllInBoxMutable(g.minX, g.minY, g.minZ, g.maxX, g.maxY, g.maxZ)) {
            IBlockState s = world.getBlockState(p);
            if (s.getMaterial() == Material.WATER && s.getBlock() instanceof BlockLiquid && s.getValue(BlockLiquid.LEVEL) != 0) {
                n++;
            }
        }
        return n;
    }

    private static String name(StructureComponent c) {
        try {
            java.lang.reflect.Method m = c.getClass().getDeclaredMethod("element");
            m.setAccessible(true);
            Object e = m.invoke(c);
            java.lang.reflect.Field loc = e.getClass().getDeclaredField("location");
            loc.setAccessible(true);
            return String.valueOf(loc.get(e));
        } catch (ReflectiveOperationException ignored) {
            return "";
        }
    }

    private static StructureStart startAt(WorldServer world, BlockPos centre) {
        try {
            world.getChunk(centre.getX() >> 4, centre.getZ() >> 4);
            Object gen = com.exiledradio.villagerbackport.village.modern.MapGenModernVillage.of(world);
            java.lang.reflect.Field f = net.minecraft.world.gen.structure.MapGenStructure.class.getDeclaredField("structureMap");
            f.setAccessible(true);
            for (Object o : ((Map<?, ?>) f.get(gen)).values()) {
                StructureStart start = (StructureStart) o;
                if (start.getBoundingBox().isVecInside(new BlockPos(centre.getX(), start.getBoundingBox().minY, centre.getZ()))) {
                    return start;
                }
            }
        } catch (Exception e) {
            log("start: " + e);
        }
        return null;
    }
}

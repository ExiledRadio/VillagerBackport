package com.exiledradio.villagerbackport.village.modern;

import com.exiledradio.villagerbackport.selftest.Check;
import com.exiledradio.villagerbackport.selftest.SelfTest;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraftforge.common.DimensionManager;

import java.util.Random;

/**
 * Water in village pieces: the plains fountain's falls through open cells, which stay open (they were filled with dirt),
 * and a farm's channel over a drop is still held in from below.
 */
public final class FountainSelfTest implements SelfTest {
    private static final BlockPos AT = new BlockPos(6400, 150, 6400);

    @Override
    public String name() {
        return "fountain";
    }

    @Override
    public void run(Check c) {
        WorldServer world = DimensionManager.getWorld(0);
        for (int dx = -16; dx <= 32; dx += 16) {
            for (int dz = -16; dz <= 32; dz += 16) {
                world.getChunk(AT.add(dx, 0, dz));
            }
        }
        for (String kind : new String[] {"", "zombie/"}) {
            for (Rotation turn : Rotation.values()) {
                String what = kind + "plains_fountain_01 " + turn;
                StructureBoundingBox box = place(c, world, "village/plains/town_centers", "village/plains/" + kind + "town_centers/plains_fountain_01", turn);
                if (box == null) {
                    continue;
                }
                int water = 0;
                String soil = null;
                for (BlockPos p : BlockPos.getAllInBox(box.minX, box.minY + 1, box.minZ, box.maxX, box.maxY, box.maxZ)) {
                    IBlockState s = world.getBlockState(p);
                    water += s.getMaterial() == Material.WATER ? 1 : 0;
                    if (s.getMaterial() == Material.GROUND || s.getMaterial() == Material.GRASS || s.getMaterial() == Material.SAND) {
                        soil = s + " at " + p.subtract(AT);
                    }
                }
                c.eq(null, soil, what + " has no dirt on it");
                c.eq(17, water, what + " has its water");
            }
        }
        // A farm on a drop: its water is the bottom layer, with nothing of the piece under it.
        StructureBoundingBox farm = place(c, world, "village/plains/houses", "village/plains/houses/plains_small_farm_1", Rotation.NONE);
        if (farm != null) {
            int water = 0, held = 0;
            for (BlockPos p : BlockPos.getAllInBox(farm.minX, farm.minY, farm.minZ, farm.maxX, farm.minY, farm.maxZ)) {
                if (world.getBlockState(p).getMaterial() == Material.WATER) {
                    water++;
                    held += world.getBlockState(p.down()).getMaterial().isSolid() ? 1 : 0;
                }
            }
            c.eq(7, water, "the farm's water");
            c.eq(water, held, "has ground under it on a drop");
        }
        clear(world);
    }

    private static void clear(WorldServer world) {
        for (BlockPos p : BlockPos.getAllInBox(AT.add(-14, -12, -14), AT.add(14, 14, 14))) {
            world.setBlockState(p, Blocks.AIR.getDefaultState(), 2);
        }
    }

    /** Places one piece in the open, ten blocks up. */
    private static StructureBoundingBox place(Check c, WorldServer world, String pool, String location, Rotation turn) {
        ModernPools.Element element = null;
        for (ModernPools.Element e : ModernPools.get(pool).distinct) {
            if (e instanceof ModernPools.SingleElement && location.equals(((ModernPools.SingleElement) e).location)) {
                element = e;
            }
        }
        if (!c.ok(element != null, location + " is in " + pool)) {
            return null;
        }
        clear(world);
        ModernTemplate template = ((ModernPools.SingleElement) element).template(Layout.V1_14);
        StructureBoundingBox box = StructureBoundingBox.getNewBoundingBox();
        for (ModernTemplate.BlockEntry b : template.blocks) {
            BlockPos p = AT.add(ModernTemplate.transform(b.pos, turn));
            box.expandTo(new StructureBoundingBox(p, p));
        }
        new ModernVillagePiece(element, AT, 1, turn, box, Layout.V1_14).addComponentParts(world, new Random(1),
                new StructureBoundingBox(AT.getX() - 16, 1, AT.getZ() - 16, AT.getX() + 16, 255, AT.getZ() + 16));
        return box;
    }
}

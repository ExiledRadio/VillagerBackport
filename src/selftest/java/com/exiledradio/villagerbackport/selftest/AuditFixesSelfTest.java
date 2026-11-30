package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.block.CutterKind;
import com.exiledradio.villagerbackport.block.StonecutterRecipes;
import com.exiledradio.villagerbackport.home.PanicWatch;
import com.exiledradio.villagerbackport.mechanics.SugarCane;
import com.exiledradio.villagerbackport.mechanics.VanillaAdvancements;
import com.exiledradio.villagerbackport.trader.EntityWanderingTrader;

import net.minecraft.advancements.Advancement;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAIAvoidEntity;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

/**
 * {@code -Pselftest=auditfixes}: the 2026-11-29 audit's small fixes - Two by Two and A Balanced Diet (19w12a), sugar
 * cane breaking a segment a tick (1.14), the stonecutter's vanilla cuts, and zoglins frightening villagers and the
 * wandering trader (1.16-pre5; with {@link FakeNetherUpdate}'s zoglin when {@code fake-nu} exists).
 */
public final class AuditFixesSelfTest implements SelfTest {

    @Override
    public String name() {
        return "auditfixes";
    }

    @Override
    public void run(Check c) throws Exception {
        WorldServer world = DimensionManager.getWorld(0);
        advancements(c, world);
        sugarCane(c, world);
        stonecutter(c);
        zoglins(c, world);
    }

    private static boolean required(Advancement advancement, String criterion) {
        for (String[] r : advancement.getRequirements()) {
            if (r.length == 1 && r[0].equals(criterion)) {
                return true;
            }
        }
        return false;
    }

    private void advancements(Check c, WorldServer world) {
        VanillaAdvancements.check(world.getMinecraftServer());
        Advancement two = world.getMinecraftServer().getAdvancementManager().getAdvancement(VanillaAdvancements.TWO_BY_TWO);
        Advancement diet = world.getMinecraftServer().getAdvancementManager().getAdvancement(VanillaAdvancements.BALANCED_DIET);
        c.ok(two != null && diet != null, "both advancements are loaded");
        if (two == null || diet == null) {
            return;
        }
        if (ModConfig.foxes.enabled) {
            c.ok(required(two, VanillaAdvancements.FOX_CRITERION), "Two by Two needs a fox, as a requirement of its own");
            c.ok(required(diet, VanillaAdvancements.SWEET_BERRIES_CRITERION), "A Balanced Diet needs sweet berries");
        }
        if (ModConfig.cats.enabled) {
            c.ok(required(two, VanillaAdvancements.CAT_CRITERION), "Two by Two needs a cat");
        }
        if (ModConfig.bamboo.enabled) {
            c.ok(required(two, VanillaAdvancements.PANDA_CRITERION), "Two by Two needs a panda");
        }
        if (ModConfig.flora.enabled) {
            c.ok(required(diet, VanillaAdvancements.SUSPICIOUS_STEW_CRITERION), "A Balanced Diet needs suspicious stew");
        }
        c.ok(two.getCriteria().containsKey("bred_ocelot") && diet.getCriteria().containsKey("apple"),
                "vanilla's own criteria stay");
        int before = two.getCriteria().size() + diet.getCriteria().size();
        VanillaAdvancements.check(world.getMinecraftServer());
        c.eq(before, two.getCriteria().size() + diet.getCriteria().size(), "a second check adds nothing");
    }

    /** A column of three on dirt by water; the dirt goes. */
    private static BlockPos column(WorldServer world, BlockPos at) {
        world.getChunk(at);
        for (BlockPos p : BlockPos.getAllInBox(at.add(-2, -2, -2), at.add(2, 5, 2))) {
            world.setBlockState(p, p.getY() < at.getY() ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2 | 16);
        }
        world.setBlockState(at, Blocks.DIRT.getDefaultState(), 2 | 16);
        world.setBlockState(at.east(), Blocks.WATER.getDefaultState(), 2 | 16);
        for (int i = 1; i <= 3; i++) {
            world.setBlockState(at.up(i), Blocks.REEDS.getDefaultState(), 2 | 16);
        }
        return at;
    }

    private static int canes(WorldServer world, BlockPos at) {
        int n = 0;
        for (int i = 1; i <= 3; i++) {
            n += world.getBlockState(at.up(i)).getBlock() == Blocks.REEDS ? 1 : 0;
        }
        return n;
    }

    private static void step(WorldServer world) {
        world.getWorldInfo().setWorldTotalTime(world.getTotalWorldTime() + 1L);
        SugarCane.tick(world);
    }

    private void sugarCane(Check c, WorldServer world) {
        boolean was = ModConfig.mechanics.sugarCaneSegments;
        try {
            ModConfig.mechanics.sugarCaneSegments = true;
            BlockPos at = column(world, new BlockPos(13000, 100, 13000));
            world.setBlockState(at, Blocks.STONE.getDefaultState(), 3);
            c.eq(3, canes(world, at), "the cane still stands the tick its dirt goes");
            c.eq(1, SugarCane.pending(world), "its bottom segment waits a tick");
            step(world);
            c.eq(2, canes(world, at), "one tick later the bottom segment breaks");
            step(world);
            c.eq(1, canes(world, at), "then the next");
            step(world);
            c.eq(0, canes(world, at), "then the last");
            List<EntityItem> drops = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at).grow(3));
            int count = 0;
            for (EntityItem item : drops) {
                count += item.getItem().getItem() == net.minecraft.init.Items.REEDS ? item.getItem().getCount() : 0;
                item.setDead();
            }
            c.eq(3, count, "each segment drops its sugar cane");
            c.eq(0, SugarCane.pending(world), "nothing left waiting");
            world.setBlockState(at.east(), Blocks.AIR.getDefaultState(), 2 | 16);

            ModConfig.mechanics.sugarCaneSegments = false;
            at = column(world, new BlockPos(13010, 100, 13000));
            world.setBlockState(at, Blocks.STONE.getDefaultState(), 3);
            c.eq(0, canes(world, at), "with the setting off the column falls at once, as 1.12.2");
            world.setBlockState(at.east(), Blocks.AIR.getDefaultState(), 2 | 16);
            for (EntityItem item : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at).grow(3))) {
                item.setDead();
            }
        } finally {
            ModConfig.mechanics.sugarCaneSegments = was;
        }
    }

    private static boolean cuts(Item from, int fromMeta, Item to, int toMeta, int count) {
        for (ItemStack s : StonecutterRecipes.of(CutterKind.STONE).resultsFor(new ItemStack(from, 1, fromMeta))) {
            if (s.getItem() == to && s.getMetadata() == toMeta && s.getCount() == count) {
                return true;
            }
        }
        return false;
    }

    private void stonecutter(Check c) {
        StonecutterRecipes.invalidate();
        Item stone = Item.getItemFromBlock(Blocks.STONE);
        c.ok(cuts(Item.getItemFromBlock(Blocks.PURPUR_BLOCK), 0, Item.getItemFromBlock(Blocks.PURPUR_PILLAR), 0, 1),
                "purpur block cuts to a purpur pillar (1.14)");
        c.ok(cuts(stone, 0, Item.getItemFromBlock(Blocks.STONEBRICK), 0, 1)
                        && cuts(stone, 0, Item.getItemFromBlock(Blocks.STONE_BRICK_STAIRS), 0, 1),
                "stone still cuts to stone bricks and their stairs");
        boolean button = false;
        for (ItemStack s : StonecutterRecipes.of(CutterKind.STONE).resultsFor(new ItemStack(stone))) {
            button |= s.getItem() == Item.getItemFromBlock(Blocks.STONE_BUTTON)
                    || s.getItem() == Item.getItemFromBlock(Blocks.STONE_PRESSURE_PLATE);
        }
        c.ok(!button, "no buttons or pressure plates, which vanilla does not cut");
        c.ok(StonecutterRecipes.vanillaCutSpecs().contains("*:copper_block=*:copper_grate*4")
                        && StonecutterRecipes.vanillaCutSpecs().contains("*:tuff=*:chiseled_tuff"),
                "copper grates (4 per block) and chiseled tuff are listed for the backports that add them");
    }

    private static double frightRange(EntityLivingBase mob) throws Exception {
        Method m = PanicWatch.class.getDeclaredMethod("frightRange", EntityLivingBase.class);
        m.setAccessible(true);
        return (Double) m.invoke(null, mob);
    }

    private void zoglins(Check c, WorldServer world) throws Exception {
        Class<? extends Entity> zoglin = PanicWatch.zoglin();
        if (!FakeNetherUpdate.active()) {
            c.ok(zoglin == null, "without the Nether Update no zoglin is looked for");
            return;
        }
        c.ok(zoglin == FakeNetherUpdate.Zoglin.class, "the Nether Update's zoglin is found by name");
        c.eq(10.0D, frightRange(new FakeNetherUpdate.Zoglin(world)), "a zoglin frightens villagers from 10 blocks (1.16)");
        c.eq(0.0D, frightRange(new EntityVillager(world)), "a villager does not");
        EntityWanderingTrader trader = new EntityWanderingTrader(world);
        boolean avoids = false;
        Field type = null;
        for (Field f : EntityAIAvoidEntity.class.getDeclaredFields()) {
            if (f.getType() == Class.class) {
                type = f;
            }
        }
        type.setAccessible(true);
        for (EntityAITasks.EntityAITaskEntry entry : trader.tasks.taskEntries) {
            if (entry.action instanceof EntityAIAvoidEntity && type.get(entry.action) == zoglin) {
                avoids = true;
            }
        }
        c.ok(avoids, "the wandering trader runs from zoglins");
    }
}

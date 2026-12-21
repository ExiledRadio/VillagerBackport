package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.block.BlockComposter;
import com.exiledradio.villagerbackport.block.FurnaceKind;
import com.exiledradio.villagerbackport.block.ModSounds;
import com.exiledradio.villagerbackport.block.TileEntityComposter;
import com.exiledradio.villagerbackport.building.BuildingContent;
import com.exiledradio.villagerbackport.crossbow.CrossbowContent;
import com.exiledradio.villagerbackport.crossbow.EntityCrossbowFirework;
import com.exiledradio.villagerbackport.illager.EntityPillager;
import com.exiledradio.villagerbackport.raid.OminousBanner;
import com.exiledradio.villagerbackport.raid.RaidManager;
import com.exiledradio.villagerbackport.raid.RaidTestAccess;
import com.exiledradio.villagerbackport.raid.Raids;
import com.exiledradio.villagerbackport.raid.VillageRaid;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.BlockDropper;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityVindicator;
import net.minecraft.entity.monster.EntityWitch;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.projectile.EntityArrow;
import net.minecraft.entity.projectile.EntityPotion;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.tileentity.TileEntityHopper;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * {@code -Pselftest=raids114}: 1.14's raid and workstation pieces from the xisumavoid audit - witches heal raiders, a
 * raider takes up a dropped ominous banner, natural pillagers are sometimes captains, pillager crossbows fire rockets
 * and wear out; the blast furnace melts iron and gold gear and is made with smooth stone; the composter's full and
 * ready steps, sounds, hoppers and droppers.
 */
public final class Raids114SelfTest implements SelfTest {

    private final List<Entity> spawned = new ArrayList<Entity>();

    @Override
    public String name() {
        return "raids114";
    }

    @Override
    public void run(Check c) {
        WorldServer world = DimensionManager.getWorld(0);
        try {
            captains(c, world);
            crossbow(c, world);
            if (Raids.usingOwnRaids()) {
                raid(c, world);
            }
            blastFurnace(c, world);
            composter(c, world);
        } finally {
            for (Entity e : this.spawned) {
                e.setDead();
            }
            this.spawned.clear();
        }
    }

    private <T extends Entity> T add(WorldServer world, T entity, BlockPos at) {
        entity.setPosition(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D);
        world.spawnEntity(entity);
        this.spawned.add(entity);
        return entity;
    }

    private static BlockPos floor(WorldServer world, BlockPos centre) {
        world.getChunk(centre);
        for (BlockPos p : BlockPos.getAllInBox(centre.add(-12, -1, -12), centre.add(12, 4, 12))) {
            world.setBlockState(p, p.getY() == centre.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2 | 16);
        }
        return centre;
    }

    // --- natural captains ------------------------------------------------------------------------

    private static void captains(Check c, WorldServer world) {
        BlockPos at = new BlockPos(11000, 100, 11000);
        world.getChunk(at);
        int captains = 0;
        int n = 2000;
        boolean banners = true;
        for (int i = 0; i < n; i++) {
            EntityPillager p = new EntityPillager(world);
            p.setPosition(at.getX(), at.getY(), at.getZ());
            p.onInitialSpawn(world.getDifficultyForLocation(at), null);
            if (p.isPatrolLeader()) {
                captains++;
                banners &= OminousBanner.isOminous(p.getItemStackFromSlot(EntityEquipmentSlot.HEAD));
            }
        }
        // 6% of 2000 is 120; four standard deviations either way.
        c.ok(captains >= 80 && captains <= 165, "a natural pillager is a captain about 6% of the time (" + captains + " of " + n + ")");
        c.ok(banners, "each natural captain wears the ominous banner");
        int eventCaptains = 0;
        for (int i = 0; i < 500; i++) {
            EntityPillager p = new EntityPillager(world);
            p.setPosition(at.getX(), at.getY(), at.getZ());
            p.markEventSpawn();
            p.onInitialSpawn(world.getDifficultyForLocation(at), null);
            eventCaptains += p.isPatrolLeader() ? 1 : 0;
        }
        c.eq(0, eventCaptains, "a patrol's or raid's pillager never rolls for captain");
    }

    // --- crossbow --------------------------------------------------------------------------------

    private void crossbow(Check c, WorldServer world) {
        if (!CrossbowContent.enabled() || CrossbowContent.crossbow == null) {
            return;
        }
        BlockPos at = floor(world, new BlockPos(11100, 100, 11100));
        EntityPig target = add(world, new EntityPig(world), at.east(8));

        EntityPillager pillager = add(world, new EntityPillager(world), at);
        pillager.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(CrossbowContent.crossbow));
        pillager.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, new ItemStack(Items.FIREWORKS, 5));
        pillager.attackEntityWithRangedAttack(target, 1.0F);
        c.eq(4, pillager.getHeldItemOffhand().getCount(), "a rocket in the off hand is used up by one shot");
        c.eq(1, count(world, at, EntityCrossbowFirework.class), "the pillager fires a rocket");
        c.eq(3, pillager.getHeldItemMainhand().getItemDamage(), "a rocket wears its crossbow by 3");

        pillager.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, ItemStack.EMPTY);
        int arrowsBefore = count(world, at, EntityArrow.class);
        pillager.attackEntityWithRangedAttack(target, 1.0F);
        c.eq(arrowsBefore + 1, count(world, at, EntityArrow.class), "with no rocket it fires a bolt");
        c.eq(4, pillager.getHeldItemMainhand().getItemDamage(), "a bolt wears it by 1");

        ItemStack multishot = new ItemStack(CrossbowContent.crossbow);
        EnchantmentHelper.setEnchantments(Collections.singletonMap(CrossbowContent.multishot, 1), multishot);
        pillager.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, multishot);
        pillager.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, new ItemStack(Items.FIREWORKS, 2));
        int rocketsBefore = count(world, at, EntityCrossbowFirework.class);
        pillager.attackEntityWithRangedAttack(target, 1.0F);
        c.eq(1, pillager.getHeldItemOffhand().getCount(), "multishot fires three rockets from one");
        c.eq(rocketsBefore + 3, count(world, at, EntityCrossbowFirework.class), "three rockets fly");
        c.eq(9, pillager.getHeldItemMainhand().getItemDamage(), "each of the three wears the crossbow by 3");

        ItemStack worn = new ItemStack(CrossbowContent.crossbow);
        worn.setItemDamage(worn.getMaxDamage());
        pillager.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, worn);
        pillager.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, ItemStack.EMPTY);
        pillager.attackEntityWithRangedAttack(target, 1.0F);
        c.ok(!pillager.isHoldingCrossbow(), "a worn-out crossbow breaks and the pillager has nothing to shoot with");

        for (Entity e : world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(at).grow(24.0D),
                e -> e instanceof EntityArrow || e instanceof EntityCrossbowFirework)) {
            e.setDead();
        }
    }

    private static int count(WorldServer world, BlockPos at, Class<? extends Entity> kind) {
        int n = 0;
        for (Entity e : world.getEntitiesWithinAABB(kind, new AxisAlignedBB(at).grow(24.0D))) {
            n += e.isDead ? 0 : 1;
        }
        return n;
    }

    // --- raid: banner and witches ----------------------------------------------------------------

    private void raid(Check c, WorldServer world) {
        BlockPos at = floor(world, new BlockPos(11200, 100, 11200));
        VillageRaid raid = RaidManager.get(world).startOrExtend(at, 1);
        c.ok(raid != null, "a raid starts for the test");
        if (raid == null) {
            return;
        }
        try {
            EntityVindicator captain = add(world, new EntityVindicator(world), at);
            EntityVindicator follower = add(world, new EntityVindicator(world), at.east(3));
            EntityPillager pillager = add(world, new EntityPillager(world), at.west(3));
            EntityWitch witch = add(world, new EntityWitch(world), at.north(3));
            for (EntityLiving raider : new EntityLiving[]{captain, follower, pillager, witch}) {
                RaidTestAccess.join(raid, 1, raider);
            }
            RaidTestAccess.makeLeader(raid, 1, captain);
            c.ok(RaidTestAccess.leaderOf(raid, 1) == captain, "the wave has its captain");
            c.ok(!RaidTestAccess.canLead(witch), "a witch never leads");
            c.ok(RaidTestAccess.canLead(follower) && RaidTestAccess.canLead(pillager), "vindicators and pillagers can");

            // The captain falls and drops its banner (drop chance 2).
            captain.attackEntityFrom(DamageSource.OUT_OF_WORLD, 1000.0F);
            List<EntityItem> dropped = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at).grow(4.0D),
                    i -> i != null && OminousBanner.isOminous(i.getItem()));
            c.ok(dropped.size() == 1, "the dead captain drops the ominous banner");
            c.ok(RaidTestAccess.leaderOf(raid, 1) == null, "the wave has no captain now");
            if (dropped.size() != 1) {
                return;
            }
            EntityItem banner = dropped.get(0);
            banner.setNoPickupDelay();
            follower.onGround = true;   // freshly spawned, it has not landed yet, and only a mob on the ground plans a path
            c.ok(RaidTestAccess.wantsBanner(follower), "a raider of the wave sets off for the banner");
            c.ok(!RaidTestAccess.wantsBanner(witch), "a witch does not");
            RaidTestAccess.pickUp(pillager, banner);
            c.ok(banner.isDead, "the banner is picked up");
            c.ok(OminousBanner.isOminous(pillager.getItemStackFromSlot(EntityEquipmentSlot.HEAD)), "and worn");
            c.ok(RaidTestAccess.leaderOf(raid, 1) == pillager && RaidTestAccess.isLeaderFlag(pillager), "its wearer leads the wave");
            c.ok(pillager.isPatrolLeader(), "a pillager that takes it up is a captain");
            c.ok(!RaidTestAccess.wantsBanner(follower), "with a captain again, nobody else goes for a banner");

            // Witches.
            c.ok(RaidTestAccess.healGoal(witch) != null, "a raid witch looks for raiders to help");
            c.ok(RaidTestAccess.heldPlayerTarget(witch) != null, "her player target waits on that");
            c.eq(PotionTypes.REGENERATION, thrownAt(world, witch, follower), "she throws regeneration at a healthy raider");
            c.ok(witch.getAttackTarget() == null, "and lets it go");
            follower.setHealth(3.0F);
            c.eq(PotionTypes.HEALING, thrownAt(world, witch, follower), "healing at one down to 4 health or less");
            EntityZombie zombie = add(world, new EntityZombie(world), at.south(4));
            c.eq(PotionTypes.HARMING, thrownAt(world, witch, zombie), "harm at anything else, as before");
            RaidTestAccess.startHealCooldown(witch);
            c.ok(RaidTestAccess.healCoolingDown(witch), "helping starts a 200-tick cooldown");
            c.ok(!RaidTestAccess.heldPlayerTarget(witch).shouldExecute(), "during which she picks no player");
        } finally {
            RaidTestAccess.stop(raid);
        }
    }

    private PotionType thrownAt(WorldServer world, EntityWitch witch, EntityLiving target) {
        witch.setAttackTarget(target);
        EntityPotion potion = new EntityPotion(world, witch,
                PotionUtils.addPotionToItemStack(new ItemStack(Items.SPLASH_POTION), PotionTypes.HARMING));
        world.spawnEntity(potion);
        this.spawned.add(potion);
        return PotionUtils.getPotionFromItem(potion.getPotion());
    }

    // --- blast furnace ---------------------------------------------------------------------------

    private static void blastFurnace(Check c, WorldServer world) {
        Item[] gear = {Items.IRON_SWORD, Items.IRON_PICKAXE, Items.IRON_CHESTPLATE, Items.IRON_HORSE_ARMOR,
                Items.GOLDEN_AXE, Items.GOLDEN_HELMET, Items.GOLDEN_HORSE_ARMOR, Items.CHAINMAIL_BOOTS};
        for (Item item : gear) {
            c.ok(FurnaceKind.BLAST_FURNACE.accepts(new ItemStack(item)), "the blast furnace melts " + item.getRegistryName());
            c.ok(!FurnaceKind.SMOKER.accepts(new ItemStack(item)), "the smoker does not take " + item.getRegistryName());
        }
        c.ok(FurnaceKind.BLAST_FURNACE.accepts(new ItemStack(Blocks.IRON_ORE)), "the blast furnace still smelts ores");
        c.ok(!FurnaceKind.BLAST_FURNACE.accepts(new ItemStack(Blocks.SAND)), "and still refuses sand");
        c.ok(!FurnaceKind.BLAST_FURNACE.accepts(new ItemStack(Items.DIAMOND_SWORD)), "and diamond gear, which melts to nothing");

        Block blast = Block.getBlockFromName("villagerbackport:blast_furnace");
        Block smooth = Block.getBlockFromName("villagerbackport:smooth_stone");
        if (blast == null) {
            return;
        }
        ItemStack withStone = craft(world, new ItemStack(Blocks.STONE));
        if (BuildingContent.enabled() && smooth != null) {
            c.ok(craft(world, new ItemStack(smooth)).getItem() == Item.getItemFromBlock(blast), "the blast furnace is made with smooth stone");
            c.ok(withStone.isEmpty(), "not with stone");
            c.ok(CraftingManager.REGISTRY.getObject(new ResourceLocation("villagerbackport", "blast_furnace_from_stone")) == null,
                    "the stone recipe is only there without the building blocks");
        } else {
            c.ok(withStone.getItem() == Item.getItemFromBlock(blast), "without smooth stone it is made with stone");
        }
        c.ok(ModSounds.blastFurnaceCrackle != null && ModSounds.smokerSmoke != null, "the blast furnace and smoker sounds are registered");
    }

    private static ItemStack craft(WorldServer world, ItemStack bottom) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < 3; i++) {
            grid.setInventorySlotContents(i, new ItemStack(Items.IRON_INGOT));
            grid.setInventorySlotContents(6 + i, bottom.copy());
        }
        grid.setInventorySlotContents(3, new ItemStack(Items.IRON_INGOT));
        grid.setInventorySlotContents(4, new ItemStack(Blocks.FURNACE));
        grid.setInventorySlotContents(5, new ItemStack(Items.IRON_INGOT));
        return CraftingManager.findMatchingResult(grid, world);
    }

    // --- composter -------------------------------------------------------------------------------

    private void composter(Check c, WorldServer world) {
        Block composter = Block.getBlockFromName("villagerbackport:composter");
        if (!(composter instanceof BlockComposter)) {
            return;
        }
        BlockPos pos = floor(world, new BlockPos(11300, 100, 11300));
        // The test world is kept between runs: drop a tick an earlier run left scheduled here.
        world.getPendingBlockUpdates(new net.minecraft.world.gen.structure.StructureBoundingBox(pos, pos.add(1, 1, 1)), true);
        world.setBlockState(pos, composter.getDefaultState(), 2);
        ItemStack cake = new ItemStack(Items.CAKE);

        for (int i = 0; i < 6; i++) {
            BlockComposter.compostOne(world, pos, cake, true);
        }
        c.eq(6, level(world, pos), "six sure items fill it to 6");
        TileEntity te = world.getTileEntity(pos);
        c.ok(te instanceof TileEntityComposter && ((TileEntityComposter) te).isItemValidForSlot(0, cake), "a hopper can still feed it at 6");

        // A hopper above.
        ItemStack left = TileEntityHopper.putStackInInventoryAllSlots(null, (TileEntityComposter) te, cake.copy(), EnumFacing.UP);
        c.ok(left.isEmpty(), "a hopper's item goes in");
        c.eq(BlockComposter.FULL, level(world, pos), "the seventh makes it full (7), not ready");
        List<net.minecraft.world.NextTickListEntry> ticks = world.getPendingBlockUpdates(
                new net.minecraft.world.gen.structure.StructureBoundingBox(pos, pos.add(1, 1, 1)), false);
        c.ok(ticks != null && ticks.size() == 1 && ticks.get(0).getBlock() == composter
                && ticks.get(0).scheduledTime - world.getTotalWorldTime() == 20L, "a full composter finishes 20 ticks later");
        c.ok(!BlockComposter.compostOne(world, pos, cake, false) && level(world, pos) == BlockComposter.FULL, "a full one takes nothing");
        c.ok(!((TileEntityComposter) te).isItemValidForSlot(0, cake), "nor from a hopper");

        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Items.CAKE, 3));
        IBlockState state = world.getBlockState(pos);
        boolean used = composter.onBlockActivated(world, pos, state, player, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        c.ok(used && player.getHeldItemMainhand().getCount() == 3, "clicking a full one with an item uses the click and keeps the item");

        composter.updateTick(world, pos, world.getBlockState(pos), world.rand);
        c.eq(BlockComposter.READY, level(world, pos), "a second later it is ready (8)");

        used = composter.onBlockActivated(world, pos, world.getBlockState(pos), player, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 1.0F, 0.5F);
        List<EntityItem> meal = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(pos).grow(0.5D, 1.0D, 0.5D),
                i -> i != null && i.getItem().getItem() == Items.DYE && i.getItem().getMetadata() == 15);
        c.ok(used && level(world, pos) == 0 && meal.size() == 1, "emptying it gives bone meal and resets it");
        for (EntityItem i : meal) {
            i.setDead();
        }
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);

        // A dropper above, facing down.
        BlockPos up = pos.up();
        world.setBlockState(up, Blocks.DROPPER.getDefaultState().withProperty(BlockDispenser.FACING, EnumFacing.DOWN), 2);
        TileEntity dropperTe = world.getTileEntity(up);
        if (dropperTe instanceof TileEntityDispenser) {
            ((TileEntityDispenser) dropperTe).setInventorySlotContents(0, new ItemStack(Items.CAKE, 2));
            try {
                Method dispense = ObfuscationReflectionHelper.findMethod(BlockDropper.class, "func_176439_d", void.class,
                        net.minecraft.world.World.class, BlockPos.class);
                dispense.invoke(Blocks.DROPPER, world, up);
                c.eq(1, level(world, pos), "a dropper above fills it");
                c.eq(1, ((TileEntityDispenser) dropperTe).getStackInSlot(0).getCount(), "one item at a time");
            } catch (ReflectiveOperationException | RuntimeException e) {
                c.fail("dropping into the composter: " + e);
            }
        } else {
            c.fail("no dropper tile entity");
        }
        world.setBlockState(up, Blocks.AIR.getDefaultState(), 2);

        c.ok(ModSounds.composterFill != null && ModSounds.composterFillSuccess != null && ModSounds.composterEmpty != null
                && ModSounds.composterReady != null, "the composter's 1.14 sounds are registered");
        for (String file : new String[]{"fill1", "fill_success1", "empty1", "ready1"}) {
            c.ok(soundListed("villagerbackport/block/composter/" + file + ".ogg"),
                    "composter sound " + file + ".ogg is one Core downloads");
        }
        world.setBlockState(pos, Blocks.AIR.getDefaultState(), 2);
    }

    private static int level(WorldServer world, BlockPos pos) {
        IBlockState state = world.getBlockState(pos);
        return state.getBlock() instanceof BlockComposter ? state.getValue(BlockComposter.LEVEL) : -1;
    }

    /** @return whether Backport Core downloads this file from Mojang ({@code namespace/path under sounds/}); it is in no jar since Core 1.9.1 */
    private static boolean soundListed(String file) {
        try (java.io.InputStream in = net.minecraftforge.fml.common.Loader.class.getClassLoader().getResourceAsStream("backportcore/mojang_sounds.txt")) {
            for (String line : org.apache.commons.io.IOUtils.readLines(in, java.nio.charset.StandardCharsets.UTF_8)) {
                if (line.endsWith(" " + file)) {
                    return true;
                }
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return false;
    }
}

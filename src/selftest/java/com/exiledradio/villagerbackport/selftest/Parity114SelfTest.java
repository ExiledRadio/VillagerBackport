package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.backportcore.gameevent.GameEvent;
import com.exiledradio.backportcore.gameevent.GameEventContext;
import com.exiledradio.backportcore.gameevent.GameEventListener;
import com.exiledradio.backportcore.gameevent.GameEvents;
import com.exiledradio.backportcore.gameevent.PositionSource;
import com.exiledradio.villagerbackport.bamboo.EntityPanda;
import com.exiledradio.villagerbackport.block.BlockBell;
import com.exiledradio.villagerbackport.block.ContainerGrindstone;
import com.exiledradio.villagerbackport.block.ModSounds;
import com.exiledradio.villagerbackport.block.ModStats;
import com.exiledradio.villagerbackport.crossbow.CrossbowContent;
import com.exiledradio.villagerbackport.crossbow.EntityCrossbowArrow;
import com.exiledradio.villagerbackport.flora.FloraContent;
import com.exiledradio.villagerbackport.fox.EntityFox;
import com.exiledradio.villagerbackport.fox.FoxPrey;
import com.exiledradio.villagerbackport.mechanics.Parity114;
import com.exiledradio.villagerbackport.mechanics.Targeting;
import com.exiledradio.villagerbackport.raid.OminousBanner;
import com.exiledradio.villagerbackport.raid.RaidManager;
import com.exiledradio.villagerbackport.raid.RaidTestAccess;
import com.exiledradio.villagerbackport.raid.Raids;
import com.exiledradio.villagerbackport.raid.VillageRaid;
import com.exiledradio.villagerbackport.trader.EntityWanderingTrader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockDispenser;
import net.minecraft.block.state.IBlockState;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityAgeable;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityBlaze;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.passive.EntityPig;
import net.minecraft.entity.passive.EntitySheep;
import net.minecraft.entity.passive.EntitySkeletonHorse;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.projectile.EntityTippedArrow;
import net.minecraft.init.Blocks;
import net.minecraft.init.Enchantments;
import net.minecraft.init.Items;
import net.minecraft.init.MobEffects;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemMonsterPlacer;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntityDispenser;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * {@code -Pselftest=parity114}: the third round of 1.14 gaps from the xisumavoid audit - fox and panda game events,
 * fox prey, food and weapons, wolves, blazes, sweating villagers, undead foals, dispenser shears, bells and arrows,
 * shields, recipes, banner copies, barrel and lantern sounds, the grindstone, the trader's invisibility, statistics.
 */
public final class Parity114SelfTest implements SelfTest {

    /** Game events for this test only: switched on while it runs. */
    private static boolean eventsOn;
    private static boolean required;

    private final List<Entity> spawned = new ArrayList<Entity>();

    @Override
    public String name() {
        return "parity114";
    }

    @Override
    public void run(Check c) {
        WorldServer world = DimensionManager.getWorld(0);
        try {
            gameEvents(c, world);
            fox(c, world);
            mobs(c, world);
            dispenser(c, world);
            arrows(c, world);
            recipes(c, world);
            blocks(c, world);
        } finally {
            eventsOn = false;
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
        for (BlockPos p : BlockPos.getAllInBox(centre.add(-8, -1, -8), centre.add(8, 4, 8))) {
            world.setBlockState(p, p.getY() == centre.getY() - 1 ? Blocks.STONE.getDefaultState() : Blocks.AIR.getDefaultState(), 2 | 16);
        }
        return centre;
    }

    // --- game events -----------------------------------------------------------------------------

    private static final class Heard implements GameEventListener {
        final List<GameEvent> events = new ArrayList<GameEvent>();
        final BlockPos at;

        Heard(BlockPos at) {
            this.at = at;
        }

        @Override
        public PositionSource position() {
            return new PositionSource.Block(this.at);
        }

        @Override
        public int radius() {
            return 16;
        }

        @Override
        public boolean handle(WorldServer world, GameEvent event, Vec3d origin, GameEventContext context) {
            this.events.add(event);
            return true;
        }

        @Override
        public boolean immediate() {
            return true;
        }
    }

    private void gameEvents(Check c, WorldServer world) {
        if (!required) {
            GameEvents.require("1.20", () -> eventsOn);
            required = true;
        }
        eventsOn = true;
        BlockPos at = floor(world, new BlockPos(12000, 200, 12000));
        Heard heard = new Heard(at);
        GameEvents.add(world, heard);
        try {
            // A fox finishing its food.
            EntityFox fox = add(world, new EntityFox(world), at);
            fox.onGround = true;
            fox.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.GOLDEN_APPLE));
            setField(fox, "ticksSinceEaten", 601);
            fox.onLivingUpdate();
            c.ok(fox.getHeldItemMainhand().isEmpty(), "the fox ate its golden apple");
            c.ok(heard.events.contains(GameEvent.EAT), "a fox eating is an eat game event");
            c.ok(fox.isPotionActive(MobEffects.REGENERATION) && fox.isPotionActive(MobEffects.ABSORPTION),
                    "and the golden apple's regeneration and absorption take hold of it");

            // A panda finishing its bamboo.
            heard.events.clear();
            EntityPanda panda = add(world, new EntityPanda(world), at.east(2));
            panda.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.CAKE));
            panda.sit(true);
            panda.eat(true);
            Method counter = EntityPanda.class.getDeclaredMethod("setEatCounter", int.class);
            counter.setAccessible(true);
            Method eating = EntityPanda.class.getDeclaredMethod("handleEating");
            eating.setAccessible(true);
            for (int i = 0; i < 2000 && !panda.getHeldItemMainhand().isEmpty(); i++) {
                panda.sit(true);
                panda.eat(true);
                counter.invoke(panda, 101);
                eating.invoke(panda);
            }
            c.ok(panda.getHeldItemMainhand().isEmpty() && heard.events.contains(GameEvent.EAT), "a panda finishing its food is an eat game event");

            // A berry bush growing.
            heard.events.clear();
            Block bush = Block.getBlockFromName("villagerbackport:sweet_berry_bush");
            if (bush != null && bush != Blocks.AIR) {
                world.setBlockState(at.south(2).down(), Blocks.GRASS.getDefaultState(), 2);
                world.setBlockState(at.south(2), bush.getDefaultState(), 2);
                IBlockState before = world.getBlockState(at.south(2));
                Random always = new Random() {
                    @Override
                    public int nextInt(int bound) {
                        return 0;
                    }
                };
                bush.updateTick(world, at.south(2), before, always);
                c.ok(world.getBlockState(at.south(2)) != before, "the berry bush grew");
                c.ok(heard.events.contains(GameEvent.BLOCK_CHANGE), "a berry bush growing is a block_change game event");
                c.ok(bush.getFireSpreadSpeed(world, at.south(2), EnumFacing.UP) == 60
                        && bush.getFlammability(world, at.south(2), EnumFacing.UP) == 100, "sweet berry bushes burn (60 and 100, as 1.14)");
            }
        } catch (ReflectiveOperationException e) {
            c.fail("game events: " + e);
        } finally {
            GameEvents.remove(world, heard);
            eventsOn = false;
        }
    }

    // --- foxes -----------------------------------------------------------------------------------

    private void fox(Check c, WorldServer world) {
        BlockPos at = floor(world, new BlockPos(12100, 200, 12100));
        EntityFox fox = add(world, new EntityFox(world), at);
        fox.onUpdate();
        boolean red = fox.getFoxType() == EntityFox.Type.RED;
        String[][] goals = {{"landTarget", red ? "4" : "6"}, {"turtleTarget", red ? "4" : "6"}, {"fishTarget", red ? "6" : "4"}};
        for (String[] goal : goals) {
            Object task = null;
            try {
                Field f = EntityFox.class.getDeclaredField(goal[0]);
                f.setAccessible(true);
                task = f.get(fox);
            } catch (ReflectiveOperationException e) {
                c.fail(goal[0] + ": " + e);
            }
            int priority = -1;
            for (EntityAITasks.EntityAITaskEntry entry : fox.targetTasks.taskEntries) {
                if (entry.action == task) {
                    priority = entry.priority;
                }
            }
            c.eq(Integer.parseInt(goal[1]), priority, "a " + fox.getFoxType() + " fox's " + goal[0] + " goal");
        }
        c.ok(!FoxPrey.isSchoolingFish(new EntityPig(world)) && !FoxPrey.isBabyTurtleOnLand(new EntityPig(world)), "but not pigs");

        EntityPig pig = new EntityPig(world);
        FoxPrey.foodEffects(pig, new ItemStack(Items.SPIDER_EYE));
        c.ok(pig.isPotionActive(MobEffects.POISON), "a spider eye poisons whatever eats it");
        pig = new EntityPig(world);
        FoxPrey.foodEffects(pig, new ItemStack(Items.FISH, 1, 3));
        c.ok(pig.isPotionActive(MobEffects.POISON) && pig.isPotionActive(MobEffects.HUNGER) && pig.isPotionActive(MobEffects.NAUSEA),
                "a pufferfish poisons, starves and sickens");
        pig = new EntityPig(world);
        FoxPrey.foodEffects(pig, new ItemStack(Items.BREAD));
        c.ok(pig.getActivePotionEffects().isEmpty(), "bread does nothing");

        // A fox's held sword.
        EntityPig target = add(world, new EntityPig(world), at.east(1));
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        EnchantmentHelper.setEnchantments(Collections.singletonMap(Enchantments.FIRE_ASPECT, 1), sword);
        sword.addEnchantment(Enchantments.SHARPNESS, 5);
        fox.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, sword);
        float health = target.getHealth();
        fox.attackEntityAsMob(target);
        c.ok(health - target.getHealth() > 4.5F, "a fox's Sharpness sword hits harder (" + (health - target.getHealth()) + ")");
        c.ok(target.isBurning(), "and its Fire Aspect sets the target alight");
    }

    // --- wolves, blazes, villagers, foals, trader ------------------------------------------------

    private void mobs(Check c, WorldServer world) {
        BlockPos at = floor(world, new BlockPos(12200, 200, 12200));
        EntityWolf wolf = add(world, new EntityWolf(world), at);
        c.ok(hasTask(wolf.targetTasks, Parity114.HuntFox.class), "wolves hunt foxes");
        EntityBlaze blaze = add(world, new EntityBlaze(world), at.east(3));
        c.ok(hasTask(blaze.tasks, Parity114.BlazeAttack.class), "a blaze attacks only what it sees (1.14.3's goal)");

        EntityVillager villager = add(world, new EntityVillager(world), at.west(3));
        if (Raids.usingOwnRaids()) {
            c.ok(!Parity114.inRaid(villager), "no raid: the villager keeps cool");
            VillageRaid raid = RaidManager.get(world).startOrExtend(at, 1);
            if (raid != null) {
                c.ok(Parity114.inRaid(villager), "in a raid it sweats");
                RaidTestAccess.stop(raid);
            }
        }

        EntitySkeletonHorse horse = add(world, new EntitySkeletonHorse(world), at.north(3));
        ItemStack egg = new ItemStack(Items.SPAWN_EGG, 2);
        ItemMonsterPlacer.applyEntityIdToItemStack(egg, new ResourceLocation("skeleton_horse"));
        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        player.setHeldItem(EnumHand.MAIN_HAND, egg);
        ForgeHooks.onInteractEntity(player, horse, EnumHand.MAIN_HAND);
        List<EntitySkeletonHorse> horses = world.getEntitiesWithinAABB(EntitySkeletonHorse.class, new AxisAlignedBB(at.north(3)).grow(2.0D));
        boolean foal = false;
        for (EntitySkeletonHorse h : horses) {
            foal |= h.isChild();
            this.spawned.add(h);
        }
        c.ok(foal && egg.getCount() == 1, "a skeleton horse egg on a skeleton horse makes a foal");
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);

        EntityZombie zombie = add(world, new EntityZombie(world), at.south(3));
        c.eq(0, Targeting.restrict(zombie, EntityWanderingTrader.class, (l, t) -> true),
                "a zombie's trader target already goes by invisibility (nothing left to restrict)");
    }

    private static boolean hasTask(EntityAITasks tasks, Class<?> kind) {
        for (EntityAITasks.EntityAITaskEntry entry : tasks.taskEntries) {
            if (kind.isInstance(entry.action)) {
                return true;
            }
        }
        return false;
    }

    // --- dispenser shears ------------------------------------------------------------------------

    private void dispenser(Check c, WorldServer world) {
        BlockPos at = floor(world, new BlockPos(12300, 200, 12300));
        world.setBlockState(at, Blocks.DISPENSER.getDefaultState().withProperty(BlockDispenser.FACING, EnumFacing.EAST), 2);
        EntitySheep sheep = add(world, new EntitySheep(world), at.east());
        TileEntityDispenser te = (TileEntityDispenser) world.getTileEntity(at);
        te.setInventorySlotContents(0, new ItemStack(Items.SHEARS));
        try {
            Method dispense = ObfuscationReflectionHelper.findMethod(BlockDispenser.class, "func_176439_d", void.class,
                    net.minecraft.world.World.class, BlockPos.class);
            dispense.invoke(Blocks.DISPENSER, world, at);
        } catch (ReflectiveOperationException | RuntimeException e) {
            c.fail("dispensing shears: " + e);
        }
        c.ok(sheep.getSheared(), "a dispenser shears the sheep in front of it");
        c.eq(1, te.getStackInSlot(0).getItemDamage(), "and the shears wear by one");
        List<EntityItem> wool = world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(at.east()).grow(2.0D),
                i -> i != null && i.getItem().getItem() == Item(Blocks.WOOL));
        c.ok(!wool.isEmpty(), "dropping wool");
        for (EntityItem i : wool) {
            i.setDead();
        }
        c.ok(!Parity114.shearSheep(world, at.east(), new ItemStack(Items.SHEARS)), "a sheared sheep is not sheared again");
        world.setBlockState(at, Blocks.AIR.getDefaultState(), 2);
    }

    private static net.minecraft.item.Item Item(Block block) {
        return net.minecraft.item.Item.getItemFromBlock(block);
    }

    // --- arrows ----------------------------------------------------------------------------------

    private void arrows(Check c, WorldServer world) {
        BlockPos at = floor(world, new BlockPos(12400, 200, 12400));

        // A zombie with its shield up, facing east.
        EntityZombie zombie = add(world, new EntityZombie(world), at);
        zombie.rotationYaw = -90.0F;
        zombie.rotationYawHead = -90.0F;
        zombie.renderYawOffset = -90.0F;
        zombie.setItemStackToSlot(EntityEquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        zombie.setActiveHand(EnumHand.OFF_HAND);
        try {
            Field count = ObfuscationReflectionHelper.findField(EntityLivingBase.class, "field_184628_bn");
            count.setInt(zombie, zombie.getActiveItemStack().getMaxItemUseDuration() - 20);
        } catch (RuntimeException | IllegalAccessException e) {
            c.fail("raising the shield: " + e);
        }
        c.ok(zombie.isActiveItemStackBlocking(), "the zombie's shield is up");

        // A flaming arrow from the east: blocked, and no fire.
        EntityTippedArrow front = new EntityTippedArrow(world, at.getX() + 3.5D, at.getY() + 1.0D, at.getZ() + 0.5D);
        front.setFire(10);
        DamageSource fromFront = DamageSource.causeArrowDamage(front, null);
        c.ok(Parity114.shieldBlocks(zombie, fromFront), "an arrow from in front is blocked");
        Parity114.onArrowImpact(new ProjectileImpactEvent.Arrow(front, new RayTraceResult(zombie)));
        zombie.setFire(5);
        Parity114.onAttack(new LivingAttackEvent(zombie, fromFront, 5.0F));
        c.ok(!zombie.isBurning(), "a blocked flaming arrow sets nothing on fire");
        // From behind: not blocked, and it burns.
        EntityTippedArrow back = new EntityTippedArrow(world, at.getX() - 2.5D, at.getY() + 1.0D, at.getZ() + 0.5D);
        back.setFire(10);
        DamageSource fromBack = DamageSource.causeArrowDamage(back, null);
        c.ok(!Parity114.shieldBlocks(zombie, fromBack), "one from behind is not");
        Parity114.onArrowImpact(new ProjectileImpactEvent.Arrow(back, new RayTraceResult(zombie)));
        zombie.setFire(5);
        Parity114.onAttack(new LivingAttackEvent(zombie, fromBack, 5.0F));
        c.ok(zombie.isBurning(), "and it does");
        zombie.extinguish();

        // A piercing bolt goes through the shield.
        if (CrossbowContent.enabled()) {
            EntityCrossbowArrow bolt = new EntityCrossbowArrow(world);
            bolt.setPosition(at.getX() + 3.5D, at.getY() + 1.0D, at.getZ() + 0.5D);
            bolt.motionX = -3.0D;
            bolt.setDamage(2.0D);
            bolt.piercing().setLevel(1);
            float health = zombie.getHealth();
            zombie.hurtResistantTime = 0;
            try {
                Method hit = ObfuscationReflectionHelper.findMethod(net.minecraft.entity.projectile.EntityArrow.class, "func_184549_a",
                        void.class, RayTraceResult.class);
                hit.invoke(bolt, new RayTraceResult(zombie));
            } catch (ReflectiveOperationException | RuntimeException e) {
                c.fail("the piercing bolt: " + e);
            }
            c.ok(zombie.getHealth() < health, "a piercing bolt is not stopped by a shield");
            c.ok(zombie.isActiveItemStackBlocking(), "and the shield is still up after");

            // What the client does with the spawn packet: an arrow made without its shooter, told who it
            // is, then flown straight up from inside the player.
            FakePlayer player = new FakePlayer(world, new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "crossbow"));
            player.setPosition(at.getX() + 0.5D, at.getY() + 10.0D, at.getZ() + 0.5D);
            world.spawnEntity(player);
            net.minecraft.entity.projectile.EntityArrow shot = new EntityCrossbowArrow(world, player);
            c.ok(shot instanceof net.minecraftforge.fml.common.registry.IThrowableEntity
                    && ((net.minecraftforge.fml.common.registry.IThrowableEntity) shot).getThrower() == player
                    && new com.exiledradio.villagerbackport.crossbow.EntityCrossbowSpectralArrow(world, player).getThrower() == player,
                    "a crossbow's arrows tell the spawn packet who shot them");
            for (boolean told : new boolean[]{false, true}) {
                EntityCrossbowArrow flown = new EntityCrossbowArrow(world);
                flown.setPosition(player.posX, player.posY + player.getEyeHeight() - 0.1D, player.posZ);
                flown.motionY = 3.15D;
                if (told) {
                    flown.setThrower(player);
                }
                flown.onUpdate();
                c.eq(told, flown.motionY > 2.5D && !flown.isDead, "an arrow shot straight up " + (told ? "leaves its shooter" : "hits a shooter it does not know"));
            }
            world.removeEntityDangerously(player);
        }

        // A bell struck by an arrow on its swinging side.
        Block bell = Block.getBlockFromName("villagerbackport:bell");
        if (bell instanceof BlockBell) {
            BlockPos b = at.north(4);
            world.setBlockState(b, bell.getDefaultState(), 2);
            IBlockState state = world.getBlockState(b);
            EnumFacing facing = state.getValue(com.exiledradio.villagerbackport.block.BlockWorkstation.FACING);
            c.ok(((BlockBell) bell).ringFromHit(world, b, state, facing, new Vec3d(b.getX() + 0.5D, b.getY() + 0.5D, b.getZ() + 0.5D), null),
                    "an arrow rings a bell it hits on the side it swings toward");
            c.ok(!((BlockBell) bell).ringFromHit(world, b, state, EnumFacing.UP, new Vec3d(b.getX() + 0.5D, b.getY() + 1.0D, b.getZ() + 0.5D), null),
                    "not on its top");
            world.setBlockState(b, Blocks.AIR.getDefaultState(), 2);
        }
    }

    // --- recipes ---------------------------------------------------------------------------------

    private void recipes(Check c, WorldServer world) {
        c.eq(Items.RABBIT_STEW, craft(world, new ItemStack(Items.CARROT), ItemStack.EMPTY, new ItemStack(Items.BOWL),
                new ItemStack(Items.COOKED_RABBIT), new ItemStack(Blocks.RED_MUSHROOM), ItemStack.EMPTY, new ItemStack(Items.BAKED_POTATO)).getItem(),
                "rabbit stew is shapeless");
        c.ok(CraftingManager.REGISTRY.getObject(new ResourceLocation("minecraft", "rabbit_stew_from_red_mushroom")) != null,
                "and keeps vanilla's recipe name");
        List<ItemStack> soup = new ArrayList<ItemStack>();
        for (int i = 0; i < 6; i++) {
            soup.add(new ItemStack(Items.BEETROOT));
        }
        soup.add(1, ItemStack.EMPTY);
        soup.add(new ItemStack(Items.BOWL));
        c.eq(Items.BEETROOT_SOUP, craft(world, soup.toArray(new ItemStack[0])).getItem(), "beetroot soup is shapeless");

        if (Block.getBlockFromName("villagerbackport:lectern") != null) {
            ItemStack slab = new ItemStack(Blocks.WOODEN_SLAB);
            ItemStack shelf = new ItemStack(Blocks.BOOKSHELF);
            Block lectern = Block.getBlockFromName("villagerbackport:lectern");
            c.ok(craft(world, slab, slab, slab, ItemStack.EMPTY, shelf, ItemStack.EMPTY, ItemStack.EMPTY, slab).getItem() == Item(lectern),
                    "a lectern is four slabs and a bookshelf");
            c.ok(craft(world, slab, slab, slab, ItemStack.EMPTY, shelf, ItemStack.EMPTY, ItemStack.EMPTY, shelf).isEmpty(),
                    "not three slabs and two bookshelves");
        }

        ItemStack red = craft(world, new ItemStack(Items.DYE, 1, EnumDyeColor.RED.getDyeDamage()), ItemStack.EMPTY,
                new ItemStack(Blocks.CARPET, 1, EnumDyeColor.WHITE.getMetadata()));
        c.ok(red.getItem() == Item(Blocks.CARPET) && red.getMetadata() == EnumDyeColor.RED.getMetadata() && red.getCount() == 1,
                "a carpet is dyed in the grid");
        if (FloraContent.enabled() && FloraContent.blackDye != null) {
            ItemStack black = craft(world, new ItemStack(FloraContent.blackDye), new ItemStack(Blocks.CARPET, 1, EnumDyeColor.RED.getMetadata()));
            c.ok(black.getItem() == Item(Blocks.CARPET) && black.getMetadata() == EnumDyeColor.BLACK.getMetadata(), "with this mod's dyes too");
        }

        ItemStack ominous = OminousBanner.create();
        // A blank banner of the ominous banner's own color, so only its patterns can stop the copy.
        ItemStack blank = new ItemStack(Items.BANNER, 1, net.minecraft.item.ItemBanner.getBaseColor(ominous).getDyeDamage());
        c.ok(craft(world, ominous.copy(), blank.copy()).isEmpty(), "an Ominous Banner cannot be copied");
        ItemStack oneStripe = blank.copy();
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagCompound entity = new NBTTagCompound();
        NBTTagList patterns = new NBTTagList();
        NBTTagCompound p = new NBTTagCompound();
        p.setString("Pattern", "bs");
        p.setInteger("Color", EnumDyeColor.BLACK.getDyeDamage());
        patterns.appendTag(p);
        entity.setTag("Patterns", patterns);
        entity.setInteger("Base", net.minecraft.item.ItemBanner.getBaseColor(blank).getDyeDamage());
        tag.setTag("BlockEntityTag", entity);
        oneStripe.setTagCompound(tag);
        c.ok(!craft(world, oneStripe, blank.copy()).isEmpty(), "a one-pattern banner still can");
    }

    private static ItemStack craft(WorldServer world, ItemStack... slots) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(net.minecraft.entity.player.EntityPlayer player) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < slots.length && i < 9; i++) {
            grid.setInventorySlotContents(i, slots[i].copy());
        }
        return CraftingManager.findMatchingResult(grid, world);
    }

    // --- blocks: sounds, grindstone, stats -------------------------------------------------------

    private void blocks(Check c, WorldServer world) {
        Block lantern = Block.getBlockFromName("villagerbackport:lantern");
        if (lantern != null && lantern != Blocks.AIR) {
            c.ok(ModSounds.lanternBreak != null && lantern.getSoundType().getBreakSound() == ModSounds.lanternBreak
                    && lantern.getSoundType().getPlaceSound() == ModSounds.lanternPlace, "a lantern sounds like 1.14's lantern");
        }
        c.ok(ModSounds.barrelOpen != null && ModSounds.barrelClose != null, "the barrel has its own open and close sounds");
        com.exiledradio.villagerbackport.block.TileEntityBarrel named = new com.exiledradio.villagerbackport.block.TileEntityBarrel();
        named.setCustomName("Loot");
        com.exiledradio.villagerbackport.block.TileEntityBarrel loaded = new com.exiledradio.villagerbackport.block.TileEntityBarrel();
        loaded.readFromNBT(named.writeToNBT(new net.minecraft.nbt.NBTTagCompound()));
        c.ok(loaded.hasCustomName() && "Loot".equals(loaded.getName()), "a named barrel keeps its name when it is saved and loaded");
        for (String file : new String[]{"barrel/close", "lantern/break1", "lantern/place6"}) {
            c.ok(soundListed("backportcore/modern/block/" + file + ".ogg"),
                    file + ".ogg is one Core downloads");
        }

        // The grindstone.
        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        ContainerGrindstone grindstone = new ContainerGrindstone(player.inventory, world, BlockPos.ORIGIN);
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        sword.addEnchantment(Enchantments.SHARPNESS, 2);
        sword.setRepairCost(7);
        grindstone.getSlot(ContainerGrindstone.SLOT_TOP).putStack(sword);
        ItemStack out = grindstone.getSlot(ContainerGrindstone.SLOT_RESULT).getStack();
        c.ok(!out.isEmpty() && !out.isItemEnchanted() && out.getRepairCost() == 0, "the grindstone clears the anvil's repair cost");
        grindstone.getSlot(ContainerGrindstone.SLOT_TOP).putStack(ItemStack.EMPTY);
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        net.minecraft.item.ItemEnchantedBook.addEnchantment(book, new net.minecraft.enchantment.EnchantmentData(Enchantments.SHARPNESS, 1));
        book.setStackDisplayName("Field Notes");
        grindstone.getSlot(ContainerGrindstone.SLOT_TOP).putStack(book);
        out = grindstone.getSlot(ContainerGrindstone.SLOT_RESULT).getStack();
        c.ok(out.getItem() == Items.BOOK && "Field Notes".equals(out.getDisplayName()), "a stripped book keeps its name");
        grindstone.getSlot(ContainerGrindstone.SLOT_TOP).putStack(ItemStack.EMPTY);

        // Statistics.
        c.ok(StatList.getOneShotStat("stat.villagerbackport.interact_with_loom") == ModStats.loom && ModStats.loom != null,
                "1.14's statistics are registered");
        c.ok(ModStats.forContainer(grindstone) == ModStats.grindstone, "opening the grindstone counts");
        c.ok(ModStats.bellRing != null && ModStats.raidTrigger != null && ModStats.raidWin != null && ModStats.campfire != null,
                "and the bell, campfire and raid ones");

        // Backport Core 1.5.0's advancements.
        c.ok(com.exiledradio.backportcore.advancement.AllEffects.effect("bad_omen") == com.exiledradio.villagerbackport.raid.ModEffects.badOmen
                && com.exiledradio.backportcore.advancement.AllEffects.effect("hero_of_the_village") == com.exiledradio.villagerbackport.raid.ModEffects.heroOfTheVillage,
                "How Did We Get Here? knows this mod's Bad Omen and Hero of the Village");
        c.ok(com.exiledradio.backportcore.advancement.AllEffects.lastRequired.contains("minecraft:bad_omen")
                && com.exiledradio.backportcore.advancement.AllEffects.lastRequired.contains("minecraft:hero_of_the_village")
                && !com.exiledradio.backportcore.advancement.AllEffects.lastRequired.contains("minecraft:raid_omen"),
                "and asks for both at 1.14, not 1.21's Raid Omen (" + com.exiledradio.backportcore.advancement.AllEffects.lastRequired.size() + " effects)");
        c.ok(com.exiledradio.backportcore.advancement.MonsterHunter.mobs().contains(new ResourceLocation("villagerbackport", "pillager"))
                && com.exiledradio.backportcore.advancement.MonsterHunter.mobs().contains(new ResourceLocation("villagerbackport", "ravager")),
                "Monster Hunter counts pillagers and ravagers");
    }

    private static void setField(Object owner, String name, int value) throws ReflectiveOperationException {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        f.setInt(owner, value);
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

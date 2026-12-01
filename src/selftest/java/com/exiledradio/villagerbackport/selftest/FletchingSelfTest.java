package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.backportcore.tweak.RecipeTweaks;
import com.exiledradio.backportcore.tweak.TweakArrowRecipe;
import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.block.ContainerFletchingTable;
import com.exiledradio.villagerbackport.block.ContainerStonecutter;
import com.exiledradio.villagerbackport.block.CutterKind;
import com.exiledradio.villagerbackport.block.FletchingArrowRecipes;

import net.minecraft.block.Block;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.init.PotionTypes;
import net.minecraft.inventory.ClickType;
import net.minecraft.inventory.Slot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemArrow;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.Ingredient;
import net.minecraft.item.crafting.ShapedRecipes;
import net.minecraft.item.crafting.ShapelessRecipes;
import net.minecraft.potion.PotionType;
import net.minecraft.potion.PotionUtils;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code -Pselftest=fletching}: the fletching table's Arrows tab recipes and their two rules (arrows from scratch
 * scale, arrows from arrows never multiply), the modded-recipe reader, config lines, blocked outputs, the yield
 * setting, both tabs in one container, shift-click crafting with a full inventory (for the stonecutter too), tipped
 * arrows and their bottles, the per-tab config, CraftTweaker's list and the JEI pages' data. With Future MC
 * installed (a release rig; it can't load in the dev environment), its fletching table opens this one.
 */
public final class FletchingSelfTest implements SelfTest {

    @Override
    public String name() {
        return "fletching";
    }

    @Override
    public void run(Check c) throws Exception {
        WorldServer world = DimensionManager.getWorld(0);
        recipes(c);
        modded(c);
        configLines(c);

        BlockPos pos = new BlockPos(0, 200, 0);
        Block table = block("villagerbackport", "fletching_table");
        world.setBlockState(pos, table.getDefaultState());
        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        player.connection = new net.minecraft.network.NetHandlerPlayServer(world.getMinecraftServer(),
                new net.minecraft.network.NetworkManager(net.minecraft.network.EnumPacketDirection.SERVERBOUND), player);
        player.setPosition(0.5, 201, 0.5);
        player.inventory.clear();

        arrowsTab(c, world, pos, table, player);
        sawTab(c, world, pos, table, player);
        fullInventory(c, world, pos, table, player);
        config(c, world, pos, table, player);
        futureMc(c, world, player);
        arrowMod(c);
        jei(c);
        tweaks(c);
        world.setBlockToAir(pos);
    }

    private static Block block(String mod, String name) {
        return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(mod, name));
    }

    private static ItemStack potion(Item bottle, PotionType type) {
        return PotionUtils.addPotionToItemStack(new ItemStack(bottle), type);
    }

    private static boolean match(ItemStack tip, ItemStack shaft, ItemStack feather, Item out, int count) {
        FletchingArrowRecipes.Match m = FletchingArrowRecipes.match(tip, shaft, feather);
        return m != null && m.output.getItem() == out && m.output.getCount() == count;
    }

    private void recipes(Check c) {
        c.ok(match(new ItemStack(Items.FLINT), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER), Items.ARROW, 8),
                "flint, stick and feather make 8 arrows");
        c.ok(FletchingArrowRecipes.match(new ItemStack(Items.FLINT), new ItemStack(Items.STICK), ItemStack.EMPTY) == null,
                "no feather, no arrows");
        c.ok(match(new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.ARROW), ItemStack.EMPTY, Items.SPECTRAL_ARROW, 1),
                "glowstone dust and an arrow make a spectral arrow (half vanilla's dust, no arrows gained)");

        ItemStack swift = potion(Items.POTIONITEM, PotionTypes.SWIFTNESS);
        c.ok(match(swift, new ItemStack(Items.ARROW, 4), ItemStack.EMPTY, Items.TIPPED_ARROW, 4), "a potion tips 4 arrows");
        c.ok(match(potion(Items.SPLASH_POTION, PotionTypes.POISON), new ItemStack(Items.ARROW, 4), ItemStack.EMPTY, Items.TIPPED_ARROW, 4),
                "a splash potion tips 4");
        c.ok(match(potion(Items.LINGERING_POTION, PotionTypes.STRENGTH), new ItemStack(Items.ARROW, 8), ItemStack.EMPTY, Items.TIPPED_ARROW, 8),
                "a lingering potion tips 8, as vanilla");
        c.ok(FletchingArrowRecipes.match(potion(Items.LINGERING_POTION, PotionTypes.STRENGTH), new ItemStack(Items.ARROW, 7), ItemStack.EMPTY) == null,
                "7 arrows are not enough for a lingering potion");
        c.ok(FletchingArrowRecipes.match(potion(Items.POTIONITEM, PotionTypes.AWKWARD), new ItemStack(Items.ARROW, 4), ItemStack.EMPTY) == null,
                "an awkward potion is refused");
        c.ok(FletchingArrowRecipes.match(potion(Items.POTIONITEM, PotionTypes.MUNDANE), new ItemStack(Items.ARROW, 4), ItemStack.EMPTY) == null,
                "a mundane potion is refused");
        FletchingArrowRecipes.Match water = FletchingArrowRecipes.match(potion(Items.LINGERING_POTION, PotionTypes.WATER),
                new ItemStack(Items.ARROW, 8), ItemStack.EMPTY);
        c.ok(water != null && PotionUtils.getPotionFromItem(water.output) == PotionTypes.WATER, "water makes Arrows of Splashing");
        FletchingArrowRecipes.Match tipped = FletchingArrowRecipes.match(swift, new ItemStack(Items.ARROW, 4), ItemStack.EMPTY);
        c.ok(tipped != null && PotionUtils.getPotionFromItem(tipped.output) == PotionTypes.SWIFTNESS
                        && PotionUtils.getEffectsFromStack(tipped.output).size() == 1,
                "tipped arrows carry the potion once");
        c.eq(Items.GLASS_BOTTLE, FletchingArrowRecipes.leftover(swift).getItem(), "a drinkable potion leaves a bottle");
        c.ok(FletchingArrowRecipes.leftover(potion(Items.LINGERING_POTION, PotionTypes.STRENGTH)).isEmpty(),
                "a lingering potion leaves nothing, as vanilla's recipe");

        c.eq(FletchingArrowRecipes.FEATHER, FletchingArrowRecipes.slotFor(new ItemStack(Items.FEATHER)), "feathers go to the feather slot");
        c.eq(FletchingArrowRecipes.SHAFT, FletchingArrowRecipes.slotFor(new ItemStack(Items.STICK)), "sticks go to the shaft slot");
        c.eq(FletchingArrowRecipes.SHAFT, FletchingArrowRecipes.slotFor(new ItemStack(Items.ARROW)), "arrows go to the shaft slot");
        c.eq(FletchingArrowRecipes.TIP, FletchingArrowRecipes.slotFor(swift), "potions go to the tip slot");
        c.eq(FletchingArrowRecipes.TIP, FletchingArrowRecipes.slotFor(new ItemStack(Items.FLINT)), "flint goes to the tip slot");
        c.eq(-1, FletchingArrowRecipes.slotFor(new ItemStack(Blocks.DIRT)), "dirt goes nowhere");
        c.ok(!FletchingArrowRecipes.probe(new String[0]).isEmpty(), "/backporttweaks fletchingarrows lists recipes");
        c.ok(RecipeTweaks.systemNamed("fletchingarrows") != null, "the command's system name is fletchingarrows");
    }

    private static NonNullList<Ingredient> ingredients(Object... items) {
        NonNullList<Ingredient> out = NonNullList.create();
        for (Object item : items) {
            out.add(item instanceof ItemStack ? Ingredient.fromStacks((ItemStack) item) : Ingredient.fromItems((Item) item));
        }
        return out;
    }

    /** The reader, on recipes shaped as other mods write them, with an unregistered arrow item standing in. */
    private void modded(Check c) {
        Item modded = new ItemArrow();

        TweakArrowRecipe column = FletchingArrowRecipes.read(new ShapedRecipes("", 1, 3,
                ingredients(Items.BONE, Items.STICK, Items.FEATHER), new ItemStack(modded, 4)), 2.0F);
        c.ok(column != null && column.tip.apply(new ItemStack(Items.BONE)) && column.feather != null
                && column.output.getCount() == 8, "a 1x3 arrow recipe reads as tip, shaft, feather at twice the count");
        TweakArrowRecipe plain = FletchingArrowRecipes.read(new ShapedRecipes("", 1, 3,
                ingredients(Items.BONE, Items.STICK, Items.FEATHER), new ItemStack(modded, 4)), 1.0F);
        c.ok(plain != null && plain.output.getCount() == 4, "at yield 1.0 it makes the crafting count");

        TweakArrowRecipe loose = FletchingArrowRecipes.read(new ShapelessRecipes("", new ItemStack(modded, 3),
                ingredients(Items.FEATHER, Items.BLAZE_ROD, Items.STICK)), 2.0F);
        c.ok(loose != null && loose.tip.apply(new ItemStack(Items.BLAZE_ROD)) && loose.shaft.apply(new ItemStack(Items.STICK))
                && loose.feather != null && loose.feather.apply(new ItemStack(Items.FEATHER)) && loose.output.getCount() == 6,
                "a shapeless one finds its feather and stick");

        NonNullList<Ingredient> eight = NonNullList.create();
        for (int i = 0; i < 8; i++) {
            eight.add(Ingredient.fromItems(Items.ARROW));
        }
        eight.add(Ingredient.fromStacks(potion(Items.LINGERING_POTION, PotionTypes.POISON)));
        TweakArrowRecipe upgrade = FletchingArrowRecipes.read(new ShapelessRecipes("", new ItemStack(modded, 8), eight), 2.0F);
        c.ok(upgrade != null && upgrade.shaftCount == 8 && upgrade.output.getCount() == 8 && upgrade.tipCount == 1,
                "8 arrows and a lingering potion stay 8 for 8: arrows never multiply");

        NonNullList<Ingredient> spectralLike = ingredients(Items.ARROW, Items.REDSTONE, Items.REDSTONE, Items.REDSTONE, Items.REDSTONE);
        TweakArrowRecipe half = FletchingArrowRecipes.read(new ShapelessRecipes("", new ItemStack(modded, 2), spectralLike), 2.0F);
        c.ok(half != null && half.tipCount == 2 && half.shaftCount == 2 && half.output.getCount() == 2,
                "1 arrow and 4 redstone for 2 becomes 2 redstone and 2 arrows for 2");

        c.ok(FletchingArrowRecipes.read(new ShapedRecipes("", 1, 3,
                        ingredients(Items.BONE, Items.ARROW, Items.FEATHER), new ItemStack(modded, 4)), 2.0F) == null,
                "a column with an arrow in it is skipped, so it can't multiply arrows");
        c.ok(FletchingArrowRecipes.read(new ShapedRecipes("", 1, 3,
                ingredients(Items.FLINT, Items.STICK, Items.FEATHER), new ItemStack(Items.ARROW, 4)), 2.0F) == null,
                "vanilla's own arrow recipe is left to the built-in one");
    }

    private void configLines(Check c) {
        TweakArrowRecipe bone = FletchingArrowRecipes.parseLine("minecraft:bone+minecraft:stick+minecraft:feather=minecraft:arrow*4");
        c.ok(bone != null && bone.output.getCount() == 4 && bone.feather != null, "the config comment's example reads");
        TweakArrowRecipe counted = FletchingArrowRecipes.parseLine("minecraft:redstone*2+minecraft:arrow*2+-=minecraft:spectral_arrow*2");
        c.ok(counted != null && counted.tipCount == 2 && counted.shaftCount == 2 && counted.feather == null, "counts and '-' read");
        c.ok(FletchingArrowRecipes.parseLine("minecraft:flint+minecraft:arrow*4+-=minecraft:tipped_arrow*4") == null,
                "a tipped arrow output is refused (it would be uncraftable)");
        c.ok(FletchingArrowRecipes.parseLine("nonsense") == null, "a broken line is skipped");

        String[] extra = ModConfig.workstations.extraFletchingArrowRecipes;
        String[] blocked = ModConfig.workstations.blockedFletchingArrowOutputs;
        double yield = ModConfig.workstations.fletchingArrowYield;
        try {
            ModConfig.workstations.extraFletchingArrowRecipes = new String[] {
                    "minecraft:bone+minecraft:stick+minecraft:feather=minecraft:arrow*4"};
            FletchingArrowRecipes.invalidate();
            c.ok(match(new ItemStack(Items.BONE), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER), Items.ARROW, 4),
                    "an extra config recipe works");

            ModConfig.workstations.blockedFletchingArrowOutputs = new String[] {"minecraft:spectral_arrow", "minecraft:tipped_arrow"};
            FletchingArrowRecipes.invalidate();
            c.ok(FletchingArrowRecipes.match(new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.ARROW), ItemStack.EMPTY) == null,
                    "a blocked output is gone");
            c.ok(!FletchingArrowRecipes.tipsArrows(), "blocking tipped_arrow turns tipping off");

            ModConfig.workstations.fletchingArrowYield = 1.0D;
            FletchingArrowRecipes.invalidate();
            c.ok(match(new ItemStack(Items.FLINT), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER), Items.ARROW, 4),
                    "at yield 1.0 flint, stick and feather make 4");
        } finally {
            ModConfig.workstations.extraFletchingArrowRecipes = extra;
            ModConfig.workstations.blockedFletchingArrowOutputs = blocked;
            ModConfig.workstations.fletchingArrowYield = yield;
            FletchingArrowRecipes.invalidate();
        }
        c.ok(FletchingArrowRecipes.tipsArrows(), "settings restored");
    }

    private static int count(EntityPlayer player, Item item) {
        int n = 0;
        for (ItemStack stack : player.inventory.mainInventory) {
            if (stack.getItem() == item) {
                n += stack.getCount();
            }
        }
        return n;
    }

    /** Player inventory slot (0-8 hotbar, 9-35 main) to container index: main inventory from 2, hotbar after. */
    private static int containerIndex(int inventorySlot) {
        return inventorySlot < 9 ? 2 + 27 + inventorySlot : 2 + inventorySlot - 9;
    }

    private void arrowsTab(Check c, WorldServer world, BlockPos pos, Block table, EntityPlayer player) {
        ContainerFletchingTable box = new ContainerFletchingTable(player.inventory, world, pos, table);
        Slot tip = box.arrowSlot(FletchingArrowRecipes.TIP);
        Slot shaft = box.arrowSlot(FletchingArrowRecipes.SHAFT);
        Slot feather = box.arrowSlot(FletchingArrowRecipes.FEATHER);
        int result = box.arrowResultIndex();

        c.eq(ContainerFletchingTable.TAB_SAW, box.getTab(), "the table opens on the Saw tab");
        c.ok(!tip.isItemValid(new ItemStack(Items.FLINT)), "arrow slots are put away on the Saw tab");

        box.enchantItem(player, ContainerFletchingTable.BUTTON_TAB + ContainerFletchingTable.TAB_ARROWS);
        c.eq(ContainerFletchingTable.TAB_ARROWS, box.getTab(), "the Arrows tab button switches");
        c.ok(!box.getSlot(ContainerStonecutter.SLOT_INPUT).isItemValid(new ItemStack(Blocks.LOG)), "the saw's slot is put away on the Arrows tab");

        tip.putStack(new ItemStack(Items.FLINT, 3));
        shaft.putStack(new ItemStack(Items.STICK, 3));
        feather.putStack(new ItemStack(Items.FEATHER, 3));
        c.eq(8, box.getSlot(result).getStack().getCount(), "the result shows 8 arrows");

        box.slotClick(result, 0, ClickType.QUICK_MOVE, player);
        c.eq(24, count(player, Items.ARROW), "shift-clicking the result crafts all three");
        c.ok(!tip.getHasStack() && !feather.getHasStack() && !box.getSlot(result).getHasStack(), "the inputs are used up");

        player.inventory.clear();
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.FEATHER, 5));
        player.inventory.setInventorySlotContents(1, new ItemStack(Items.ARROW, 5));
        box.slotClick(containerIndex(0), 0, ClickType.QUICK_MOVE, player);
        box.slotClick(containerIndex(1), 0, ClickType.QUICK_MOVE, player);
        c.eq(5, feather.getStack().getCount(), "shift-clicked feathers land in the feather slot");
        c.eq(5, shaft.getStack().getCount(), "shift-clicked arrows land in the shaft slot");
        feather.putStack(ItemStack.EMPTY);

        tip.putStack(potion(Items.POTIONITEM, PotionTypes.SWIFTNESS));
        ItemStack shown = box.getSlot(result).getStack();
        c.ok(shown.getItem() == Items.TIPPED_ARROW && shown.getCount() == 4, "potion and arrows show 4 tipped arrows");
        box.slotClick(result, 0, ClickType.QUICK_MOVE, player);
        c.eq(4, count(player, Items.TIPPED_ARROW), "4 tipped arrows taken");
        c.eq(Items.GLASS_BOTTLE, tip.getStack().getItem(), "the bottle is left in the tip slot");
        c.eq(1, shaft.getStack().getCount(), "one arrow left");

        player.inventory.clear();
        box.enchantItem(player, ContainerFletchingTable.BUTTON_TAB + ContainerFletchingTable.TAB_SAW);
        c.ok(!tip.getHasStack() && !shaft.getHasStack(), "switching tabs empties the arrow slots");
        c.ok(count(player, Items.GLASS_BOTTLE) == 1 && count(player, Items.ARROW) == 1, "and gives them back");
        box.onContainerClosed(player);
    }

    private void sawTab(Check c, WorldServer world, BlockPos pos, Block table, EntityPlayer player) {
        player.inventory.clear();
        ContainerFletchingTable box = new ContainerFletchingTable(player.inventory, world, pos, table);
        box.getSlot(ContainerStonecutter.SLOT_INPUT).putStack(new ItemStack(Blocks.PLANKS, 4));
        box.enchantItem(player, 0);
        c.ok(box.getSlot(ContainerStonecutter.SLOT_RESULT).getHasStack(), "the Saw tab still cuts planks");

        box.enchantItem(player, ContainerFletchingTable.BUTTON_TAB + ContainerFletchingTable.TAB_ARROWS);
        c.ok(!box.getSlot(ContainerStonecutter.SLOT_INPUT).getHasStack() && count(player, Item.getItemFromBlock(Blocks.PLANKS)) == 4,
                "switching to Arrows gives the planks back");
        box.onContainerClosed(player);
    }

    private static int dropped(WorldServer world, EntityPlayer player, Item item) {
        int n = 0;
        for (EntityItem entity : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(player.getPosition()).grow(4))) {
            if (!entity.isDead && entity.getItem().getItem() == item) {
                n += entity.getItem().getCount();
            }
        }
        return n;
    }

    private static void clearDrops(WorldServer world, EntityPlayer player) {
        for (EntityItem entity : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(player.getPosition()).grow(4))) {
            entity.setDead();
        }
    }

    private static void fill(EntityPlayer player) {
        player.inventory.clear();
        for (int i = 0; i < 36; i++) {
            player.inventory.setInventorySlotContents(i, new ItemStack(Blocks.DIRT, 64));
        }
    }

    /** Filling the inventory but for room for part of a craft: the rest is dropped, as vanilla's crafting table. */
    private void fullInventory(Check c, WorldServer world, BlockPos pos, Block table, EntityPlayer player) {
        clearDrops(world, player);
        fill(player);
        player.inventory.setInventorySlotContents(0, new ItemStack(Items.ARROW, 60));

        ContainerFletchingTable box = new ContainerFletchingTable(player.inventory, world, pos, table);
        box.enchantItem(player, ContainerFletchingTable.BUTTON_TAB + ContainerFletchingTable.TAB_ARROWS);
        box.arrowSlot(FletchingArrowRecipes.TIP).putStack(new ItemStack(Items.FLINT, 2));
        box.arrowSlot(FletchingArrowRecipes.SHAFT).putStack(new ItemStack(Items.STICK, 2));
        box.arrowSlot(FletchingArrowRecipes.FEATHER).putStack(new ItemStack(Items.FEATHER, 2));
        box.slotClick(box.arrowResultIndex(), 0, ClickType.QUICK_MOVE, player);
        c.eq(64, count(player, Items.ARROW), "4 of the 8 arrows fit");
        c.eq(4, dropped(world, player, Items.ARROW), "the other 4 are dropped, not lost");
        c.eq(1, box.arrowSlot(FletchingArrowRecipes.TIP).getStack().getCount(), "only one craft's inputs are used");
        box.onContainerClosed(player);
        clearDrops(world, player);

        // The stonecutter had the same hole: a slab cut makes 2.
        Block cutter = block("villagerbackport", "stonecutter");
        BlockPos at = pos.east(2);
        world.setBlockState(at, cutter.getDefaultState());
        fill(player);
        ContainerStonecutter saw = new ContainerStonecutter(player.inventory, world, at, CutterKind.STONE, cutter);
        saw.getSlot(ContainerStonecutter.SLOT_INPUT).putStack(new ItemStack(Blocks.STONE, 3));
        ItemStack slab = ItemStack.EMPTY;
        for (int i = 0; i < 64 && slab.isEmpty(); i++) {
            saw.enchantItem(player, i);
            ItemStack cut = saw.getSlot(ContainerStonecutter.SLOT_RESULT).getStack();
            if (cut.getCount() == 2) {
                slab = cut.copy();
            }
        }
        c.ok(!slab.isEmpty(), "the stonecutter offers a cut of 2 from stone");
        if (!slab.isEmpty()) {
            ItemStack almost = slab.copy();
            almost.setCount(slab.getMaxStackSize() - 1);
            player.inventory.setInventorySlotContents(0, almost);
            saw.slotClick(ContainerStonecutter.SLOT_RESULT, 0, ClickType.QUICK_MOVE, player);
            c.eq(1, dropped(world, player, slab.getItem()), "the stonecutter drops the piece that didn't fit");
            c.eq(2, saw.getSlot(ContainerStonecutter.SLOT_INPUT).getStack().getCount(), "and used one block");
        }
        saw.onContainerClosed(player);
        world.setBlockToAir(at);
        clearDrops(world, player);
        player.inventory.clear();
    }

    private void config(Check c, WorldServer world, BlockPos pos, Block table, EntityPlayer player) {
        boolean saw = ModConfig.workstations.fletchingSawTab;
        boolean arrows = ModConfig.workstations.fletchingArrowTab;
        try {
            ModConfig.workstations.fletchingArrowTab = false;
            ContainerFletchingTable box = new ContainerFletchingTable(player.inventory, world, pos, table);
            box.enchantItem(player, ContainerFletchingTable.BUTTON_TAB + ContainerFletchingTable.TAB_ARROWS);
            c.ok(!box.hasTab(ContainerFletchingTable.TAB_ARROWS) && box.getTab() == ContainerFletchingTable.TAB_SAW,
                    "with the Arrows tab off it can't be picked");

            ModConfig.workstations.fletchingSawTab = false;
            ModConfig.workstations.fletchingArrowTab = true;
            box = new ContainerFletchingTable(player.inventory, world, pos, table);
            c.eq(ContainerFletchingTable.TAB_ARROWS, box.getTab(), "with the Saw tab off it opens on Arrows");

            ModConfig.workstations.fletchingArrowTab = false;
            c.ok(!table.onBlockActivated(world, pos, world.getBlockState(pos), player, EnumHand.MAIN_HAND,
                    EnumFacing.UP, 0.5F, 1.0F, 0.5F), "with both off the table does nothing (server side)");
        } finally {
            ModConfig.workstations.fletchingSawTab = saw;
            ModConfig.workstations.fletchingArrowTab = arrows;
        }
    }

    /** Future MC's table opens ours. Only on a release rig: Future MC can't load in the dev environment. */
    private void futureMc(Check c, WorldServer world, FakePlayer player) {
        if (!Loader.isModLoaded("futuremc")) {
            c.ok(true, "Future MC not installed: its table's check skipped");
            return;
        }
        Block theirs = block("futuremc", "fletching_table");
        c.ok(theirs != null && theirs != Blocks.AIR, "Future MC's fletching table exists");
        if (theirs == null || theirs == Blocks.AIR) {
            return;
        }
        BlockPos at = new BlockPos(1, 200, 1);
        world.setBlockState(at, theirs.getDefaultState());
        player.inventory.clear();
        // FML's openGui refuses fake players, so the click is checked by its event and the screen by the GUI handler.
        net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock click =
                net.minecraftforge.common.ForgeHooks.onRightClickBlock(player, EnumHand.MAIN_HAND, at, EnumFacing.UP,
                        new net.minecraft.util.math.Vec3d(0.5, 1.0, 0.5));
        c.ok(click.isCanceled() && click.getCancellationResult() == net.minecraft.util.EnumActionResult.SUCCESS,
                "right-clicking Future MC's table is taken over");
        Object opened = new com.exiledradio.villagerbackport.GuiHandler().getServerGuiElement(
                com.exiledradio.villagerbackport.GuiHandler.FLETCHING, player, world, at.getX(), at.getY(), at.getZ());
        c.ok(opened instanceof ContainerFletchingTable && ((ContainerFletchingTable) opened).canInteractWith(player),
                "and opens this table's screen, which stays open at Future MC's block");
        world.setBlockToAir(at);
    }

    /**
     * A real arrow mod: Spartan Weaponry's iron arrow (a 1x3 column of ore-dictionary ingredients, 4 per craft) and
     * explosive arrow (an arrow and gunpowder material). On G:/VBPTest/fletching its script adds a wooden arrow recipe
     * and removes the explosive one through mods.backport.FletchingArrows.
     */
    private void arrowMod(Check c) {
        if (!Loader.isModLoaded("spartanweaponry")) {
            c.ok(true, "Spartan Weaponry not installed: the arrow mod check skipped");
            return;
        }
        Item iron = ForgeRegistries.ITEMS.getValue(new ResourceLocation("spartanweaponry", "arrow_iron"));
        Item wood = ForgeRegistries.ITEMS.getValue(new ResourceLocation("spartanweaponry", "arrow_wood"));
        Item material = ForgeRegistries.ITEMS.getValue(new ResourceLocation("spartanweaponry", "material"));
        c.ok(match(new ItemStack(Items.IRON_INGOT), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER), iron, 8),
                "Spartan's iron arrow: iron, stick and feather make 8 (crafting gives 4)");
        boolean scripted = Loader.isModLoaded("crafttweaker");
        if (scripted) {
            c.ok(match(new ItemStack(Items.REDSTONE), new ItemStack(Items.STICK), new ItemStack(Items.STRING), wood, 3),
                    "the rig's script added a wooden arrow recipe");
            c.ok(FletchingArrowRecipes.match(new ItemStack(material, 1, 2), new ItemStack(Items.ARROW), ItemStack.EMPTY) == null,
                    "and removed the explosive arrow");
        } else {
            FletchingArrowRecipes.Match boom = FletchingArrowRecipes.match(new ItemStack(material, 1, 2),
                    new ItemStack(Items.ARROW), ItemStack.EMPTY);
            c.ok(boom != null && boom.output.getCount() == 1 && boom.shaft == 1, "an explosive arrow takes one arrow for one");
        }
        for (TweakArrowRecipe recipe : FletchingArrowRecipes.recipes()) {
            if (recipe.shaft.apply(new ItemStack(Items.ARROW))) {
                c.ok(recipe.output.getCount() <= recipe.shaftCount,
                        "no arrow-from-arrows recipe multiplies arrows: " + recipe.output.getItem().getRegistryName());
            }
        }
    }

    /** The JEI pages' data, through JEI's interfaces (the stand-ins in the dev environment). */
    private void jei(Check c) throws Exception {
        Class<?> pages;
        Class<?> ingredientsType;
        try {
            pages = Class.forName("com.exiledradio.villagerbackport.compat.JeiFletching");
            ingredientsType = Class.forName("mezz.jei.api.ingredients.IIngredients");
        } catch (Throwable t) {
            c.ok(true, "JEI classes not on this server: the JEI data check skipped");
            return;
        }
        Method cuts = pages.getDeclaredMethod("cuts", CutterKind.class);
        Method arrows = pages.getDeclaredMethod("arrows");
        cuts.setAccessible(true);
        arrows.setAccessible(true);

        List<?> saw = (List<?>) cuts.invoke(null, CutterKind.WOOD);
        List<?> stone = (List<?>) cuts.invoke(null, CutterKind.STONE);
        List<?> fletch = (List<?>) arrows.invoke(null);
        c.ok(!saw.isEmpty() && !stone.isEmpty(), "JEI lists saw and stonecutter cuts (" + saw.size() + ", " + stone.size() + ")");

        int tippedPages = 0;
        boolean cycles = false;
        for (Object wrapper : fletch) {
            final List<List<?>> outputs = new ArrayList<List<?>>();
            Object ingredients = Proxy.newProxyInstance(ingredientsType.getClassLoader(), new Class<?>[] {ingredientsType},
                    (proxy, method, args) -> {
                        if ("setOutputLists".equals(method.getName())) {
                            for (Object list : (List<?>) args[1]) {
                                outputs.add((List<?>) list);
                            }
                        }
                        return null;
                    });
            Method get = wrapper.getClass().getMethod("getIngredients", ingredientsType);
            get.setAccessible(true);
            get.invoke(wrapper, ingredients);
            if (!outputs.isEmpty() && !outputs.get(0).isEmpty()
                    && ((ItemStack) outputs.get(0).get(0)).getItem() == Items.TIPPED_ARROW) {
                tippedPages++;
                cycles |= outputs.get(0).size() == 3;
            }
        }
        c.ok(tippedPages > 10, "JEI has a tipped arrow page per potion (" + tippedPages + ")");
        c.ok(cycles, "each cycles through drinkable, splash and lingering");
    }

    /** Last: CraftTweaker's list can't be emptied again. */
    private void tweaks(Check c) {
        RecipeTweaks.FLETCHING_ARROW_RECIPES.add(new TweakArrowRecipe(Ingredient.fromItems(Items.FLINT), 1,
                Ingredient.fromItems(Items.STICK), 1, Ingredient.fromItems(Items.FEATHER), 1, new ItemStack(Items.ARROW, 12)));
        c.ok(match(new ItemStack(Items.FLINT), new ItemStack(Items.STICK), new ItemStack(Items.FEATHER), Items.ARROW, 12),
                "a script's recipe wins over the table's own");

        RecipeTweaks.FLETCHING_ARROW_RECIPES.remove(r -> r.output.getItem() == Items.TIPPED_ARROW);
        c.ok(!FletchingArrowRecipes.tipsArrows(), "removing tipped_arrow turns tipping off");
        c.ok(FletchingArrowRecipes.match(potion(Items.POTIONITEM, PotionTypes.SWIFTNESS), new ItemStack(Items.ARROW, 4),
                ItemStack.EMPTY) == null, "and potions no longer tip");

        RecipeTweaks.FLETCHING_ARROW_RECIPES.remove(r -> r.output.getItem() == Items.SPECTRAL_ARROW);
        c.ok(FletchingArrowRecipes.match(new ItemStack(Items.GLOWSTONE_DUST), new ItemStack(Items.ARROW), ItemStack.EMPTY) == null,
                "a removed recipe is gone");
    }
}

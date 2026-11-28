package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.flora.FloraContent;
import com.exiledradio.villagerbackport.illager.PatrolSpawner;
import com.exiledradio.villagerbackport.raid.Raids;
import com.exiledradio.villagerbackport.trader.TraderSpawner;
import net.minecraft.block.BlockPrismarine;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.inventory.Container;
import net.minecraft.inventory.InventoryCrafting;
import net.minecraft.item.EnumDyeColor;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;
import net.minecraft.item.crafting.IRecipe;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameRules;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;

import java.lang.reflect.Field;

/**
 * {@code -Pselftest=parity115}: 1.15 changes that touch this mod - the doPatrolSpawning and doTraderSpawning game
 * rules, and dark prismarine made with black dye. The librarian's 1.15 bookshelf price is in
 * {@link TradeVersionsSelfTest}.
 */
public final class Parity115SelfTest implements SelfTest {

    @Override
    public String name() {
        return "parity115";
    }

    @Override
    public void run(Check c) {
        WorldServer world = DimensionManager.getWorld(0);
        gameRules(c, world);
        darkPrismarine(c, world);
    }

    private static void gameRules(Check c, WorldServer world) {
        GameRules rules = world.getGameRules();
        c.ok(rules.hasRule(PatrolSpawner.GAME_RULE), "the world has doPatrolSpawning");
        c.eq("true", rules.getString(PatrolSpawner.GAME_RULE), "doPatrolSpawning is on by default");
        c.ok(rules.areSameType(PatrolSpawner.GAME_RULE, GameRules.ValueType.BOOLEAN_VALUE), "doPatrolSpawning is a boolean");
        c.ok(rules.hasRule(TraderSpawner.GAME_RULE), "the world has doTraderSpawning");
        c.eq("true", rules.getString(TraderSpawner.GAME_RULE), "doTraderSpawning is on by default");

        String mob = rules.getString("doMobSpawning");
        String patrol = rules.getString(PatrolSpawner.GAME_RULE);
        try {
            rules.setOrCreateGameRule("doMobSpawning", "true");
            rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, "true");
            c.ok(PatrolSpawner.allowedBy(rules), "patrols spawn with both rules on");
            rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, "false");
            c.ok(!PatrolSpawner.allowedBy(rules), "doPatrolSpawning false stops patrols");
            rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, "true");
            rules.setOrCreateGameRule("doMobSpawning", "false");
            c.ok(!PatrolSpawner.allowedBy(rules), "doMobSpawning false still stops them");
            rules.setOrCreateGameRule("doMobSpawning", "true");

            // The spawner itself: with the rule off its timer stands still, as 1.15.2's does.
            if (world.getDifficulty() != EnumDifficulty.PEACEFUL && Raids.usingOwnRaids() && ModConfig.raids.patrols) {
                PatrolSpawner spawner = new PatrolSpawner();
                Field cooldown = PatrolSpawner.class.getDeclaredField("cooldown");
                cooldown.setAccessible(true);
                TickEvent.WorldTickEvent tick = new TickEvent.WorldTickEvent(Side.SERVER, TickEvent.Phase.END, world);
                rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, "false");
                spawner.onWorldTick(tick);
                c.eq(0, cooldown.getInt(spawner), "with doPatrolSpawning off the patrol timer does not run");
                rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, "true");
                spawner.onWorldTick(tick);
                int after = cooldown.getInt(spawner);
                c.ok(after >= 12000 && after < 13200, "with it on the timer runs (" + after + ")");
            }
        } catch (ReflectiveOperationException e) {
            c.fail("PatrolSpawner's cooldown: " + e);
        } finally {
            rules.setOrCreateGameRule("doMobSpawning", mob);
            rules.setOrCreateGameRule(PatrolSpawner.GAME_RULE, patrol);
        }
    }

    private static void darkPrismarine(Check c, WorldServer world) {
        IRecipe recipe = CraftingManager.REGISTRY.getObject(new ResourceLocation("minecraft", "dark_prismarine"));
        c.ok(recipe != null, "vanilla's dark_prismarine recipe keeps its name");
        ItemStack inkSac = new ItemStack(Items.DYE, 1, EnumDyeColor.BLACK.getDyeDamage());
        if (!FloraContent.enabled() || FloraContent.blackDye == null) {
            c.ok(isDarkPrismarine(craft(world, inkSac)), "flora off: an ink sac still makes dark prismarine");
            return;
        }
        c.ok(isDarkPrismarine(craft(world, new ItemStack(FloraContent.blackDye))), "black dye makes dark prismarine (1.15)");
        c.ok(!isDarkPrismarine(craft(world, inkSac)), "an ink sac no longer goes in directly, as in current Java");
    }

    /** @return what eight prismarine shards around {@code middle} craft into */
    private static ItemStack craft(WorldServer world, ItemStack middle) {
        InventoryCrafting grid = new InventoryCrafting(new Container() {
            @Override
            public boolean canInteractWith(EntityPlayer player) {
                return true;
            }
        }, 3, 3);
        for (int i = 0; i < 9; i++) {
            grid.setInventorySlotContents(i, i == 4 ? middle.copy() : new ItemStack(Items.PRISMARINE_SHARD));
        }
        return CraftingManager.findMatchingResult(grid, world);
    }

    private static boolean isDarkPrismarine(ItemStack stack) {
        return stack.getItem() == net.minecraft.item.Item.getItemFromBlock(Blocks.PRISMARINE)
                && stack.getMetadata() == BlockPrismarine.EnumType.DARK.getMetadata();
    }
}

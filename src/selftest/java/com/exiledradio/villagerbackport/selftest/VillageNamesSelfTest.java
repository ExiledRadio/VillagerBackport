package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.compat.VillagerAccess;
import com.exiledradio.villagerbackport.job.Employment;
import com.exiledradio.villagerbackport.job.JobSiteRegistry;
import com.exiledradio.villagerbackport.data.VillagerTradeData;
import com.exiledradio.villagerbackport.trade.TradeTables;

import com.mojang.authlib.GameProfile;
import net.minecraft.block.Block;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ContainerMerchant;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumHand;
import net.minecraft.village.MerchantRecipe;
import net.minecraft.village.MerchantRecipeList;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.FMLCommonHandler;
import net.minecraftforge.fml.common.Loader;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * {@code -Pselftest=villagenames}: a right-click on a villager of every job opens its trades, the way a
 * player's click does ({@code EntityPlayer.interactOn}: the Forge interact event, then the villager).
 * Every job at every level, each after 40 ticks of updates, which is when Village Names reworked trade lists.
 * Meant to run with Village Names in {@code eclipse/mods}; without it the test still runs, as a baseline.
 */
public final class VillageNamesSelfTest implements SelfTest {

    @Override
    public String name() {
        return "villagenames";
    }

    @Override
    public void run(Check c) {
        c.ok(true, "Village Names installed: " + Loader.isModLoaded("villagenames"));
        WorldServer world = DimensionManager.getWorld(0);
        double x = world.getSpawnPoint().getX() + 0.5, y = 200, z = world.getSpawnPoint().getZ() + 0.5;

        EntityPlayerMP player = new EntityPlayerMP(FMLCommonHandler.instance().getMinecraftServerInstance(), world,
                new GameProfile(UUID.fromString("6b1f0c2e-3a4d-4e5f-8a9b-0c1d2e3f4a5b"), "SelfTestTrader"),
                new PlayerInteractionManager(world));
        player.connection = new NetHandlerPlayServer(world.getMinecraftServer(), new NetworkManager(EnumPacketDirection.SERVERBOUND), player);
        player.setPosition(x, y, z + 1.5);

        Set<String> careers = new LinkedHashSet<String>();
        for (Block block : JobSiteRegistry.allSites()) {
            careers.add(JobSiteRegistry.careerForBlock(block));
        }
        c.ok(careers.contains("farmer"), "farmer is among the careers: " + careers);

        for (String career : careers) {
            for (int level = 1; level <= 5; level++) {
                clickAt(c, world, player, career, level, x, y, z);
            }
        }
    }

    /** A villager with this job at this level, after 40 ticks of updates, right-clicked by a player. */
    private static void clickAt(Check c, WorldServer world, EntityPlayerMP player, String career, int level, double x, double y, double z) {
        String what = career + " " + level;
        EntityVillager villager = new EntityVillager(world);
        villager.setPosition(x, y, z);
        villager.setNoAI(true);
        world.spawnEntity(villager);
        try {
            if (!c.ok(Employment.assign(villager, career, false), what + ": takes the job")) {
                return;
            }
            // Traded with once, as 1.14 keeps the job of a villager with experience and no workstation.
            VillagerTradeData.setXp(villager, 1);
            for (int tier = 2; tier <= level; tier++) {
                TradeTables.unlockTier(villager, tier);
                VillagerTradeData.setAppliedLevel(villager, tier);
            }
            // Live a little first: Village Names reworks a villager's trades from its own per-tick update.
            String before = trades(villager);
            for (int i = 0; i < 40; i++) {
                villager.onUpdate();
            }
            String after = trades(villager);
            c.ok(before.equals(after), what + ": trades unchanged by the villager's updates (before " + before + ", after " + after + ")");
            player.closeScreen();
            try {
                player.interactOn(villager, EnumHand.MAIN_HAND);
            } catch (Throwable t) {
                StringWriter trace = new StringWriter();
                t.printStackTrace(new PrintWriter(trace));
                c.fail(what + ": the click threw " + trace);
                return;
            }
            c.ok(player.openContainer instanceof ContainerMerchant,
                    what + ": the click opens the trade window (open: " + player.openContainer.getClass().getSimpleName() + ")");
        } finally {
            player.closeScreen();
            villager.setDead();
        }
    }

    private static String trades(EntityVillager villager) {
        MerchantRecipeList list = VillagerAccess.getBuyingList(villager);
        if (list == null) {
            return "null";
        }
        StringBuilder out = new StringBuilder("[");
        for (MerchantRecipe recipe : list) {
            out.append(recipe.getItemToBuy().getCount()).append(' ').append(recipe.getItemToBuy().getItem().getRegistryName().getPath())
                    .append("->").append(recipe.getItemToSell().getCount()).append(' ')
                    .append(recipe.getItemToSell().getItem().getRegistryName().getPath()).append(", ");
        }
        return out.append(']').toString();
    }
}

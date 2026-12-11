package com.exiledradio.villagerbackport.bamboo;

import com.exiledradio.backportcore.structure.ModernPalette;
import com.exiledradio.villagerbackport.selftest.Check;
import com.exiledradio.villagerbackport.selftest.SelfTest;
import com.mojang.authlib.GameProfile;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.EnumPacketDirection;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.network.NetworkManager;
import net.minecraft.server.management.PlayerInteractionManager;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

import java.util.UUID;

/**
 * 1.14's {@code potted_bamboo}: a structure's {@code minecraft:potted_bamboo} is it, bamboo fills an empty pot, an empty
 * hand takes it out, and it drops the pot and the bamboo; pick block gives the bamboo.
 */
public final class PottedBambooSelfTest implements SelfTest {

    private static final org.apache.logging.log4j.Logger LOG = com.exiledradio.villagerbackport.VillagerBackport.LOGGER;
    private static final String MOD_ID = com.exiledradio.villagerbackport.VillagerBackport.MOD_ID;
    private static final BlockPos PACK_AT = new BlockPos(-24000, 120, 24000);


    private static final BlockPos AT = new BlockPos(-30000, 120, 30000);

    @Override
    public String name() {
        return "pottedbamboo";
    }

    @Override
    public void run(Check c) {
        BlockPottedPlant potted = BambooContent.pottedBamboo;
        Item bamboo = BambooContent.bambooItem;
        if (!c.ok(potted != null && bamboo != null, "potted_bamboo is registered")) {
            return;
        }
        c.eq("villagerbackport:potted_bamboo", String.valueOf(potted.getRegistryName()), "under 1.14's name");
        c.eq(Items.AIR, Item.getItemFromBlock(potted), "with no item, as in 1.14");
        IBlockState fromPack = ModernPalette.resolve("minecraft:potted_bamboo").state;
        c.eq(potted, fromPack == null ? null : fromPack.getBlock(), "a structure's minecraft:potted_bamboo is ours, not an empty pot");

        WorldServer world = DimensionManager.getWorld(0);
        world.getChunkProvider().provideChunk(AT.getX() >> 4, AT.getZ() >> 4);
        world.setBlockState(AT.down(), Blocks.STONE.getDefaultState());
        world.setBlockState(AT, Blocks.FLOWER_POT.getDefaultState());
        EntityPlayerMP player = player(world);

        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(bamboo, 2));
        PlayerInteractEvent.RightClickBlock click = new PlayerInteractEvent.RightClickBlock(player, EnumHand.MAIN_HAND, AT,
                EnumFacing.UP, new Vec3d(0.5, 0.4, 0.5));
        MinecraftForge.EVENT_BUS.post(click);
        c.eq(potted, world.getBlockState(AT).getBlock(), "right-clicking an empty pot with bamboo pots it");
        c.ok(click.isCanceled(), "and the click stops there (the bamboo is not planted)");
        c.eq(1, player.getHeldItem(EnumHand.MAIN_HAND).getCount(), "using up one bamboo");

        player.setSneaking(true);
        world.setBlockState(AT, Blocks.FLOWER_POT.getDefaultState());
        click = new PlayerInteractEvent.RightClickBlock(player, EnumHand.MAIN_HAND, AT, EnumFacing.UP, new Vec3d(0.5, 0.4, 0.5));
        MinecraftForge.EVENT_BUS.post(click);
        c.eq(Blocks.FLOWER_POT, world.getBlockState(AT).getBlock(), "sneaking with bamboo leaves the pot alone");
        player.setSneaking(false);
        world.setBlockState(AT, potted.getDefaultState());

        c.ok(!potted.onBlockActivated(world, AT, world.getBlockState(AT), player, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.4F, 0.5F),
                "a full pot ignores more bamboo");
        player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(Blocks.RED_FLOWER));
        c.ok(!potted.onBlockActivated(world, AT, world.getBlockState(AT), player, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.4F, 0.5F),
                "and a poppy");
        c.eq(potted, world.getBlockState(AT).getBlock(), "keeping its bamboo");
        player.setHeldItem(EnumHand.MAIN_HAND, ItemStack.EMPTY);
        c.ok(potted.onBlockActivated(world, AT, world.getBlockState(AT), player, EnumHand.MAIN_HAND, EnumFacing.UP, 0.5F, 0.4F, 0.5F),
                "an empty hand takes the bamboo out");
        c.eq(bamboo, player.getHeldItem(EnumHand.MAIN_HAND).getItem(), "into the hand");
        c.eq(Blocks.FLOWER_POT, world.getBlockState(AT).getBlock(), "leaving an empty pot");

        world.setBlockState(AT, potted.getDefaultState());
        c.eq(bamboo, potted.getPickBlock(world.getBlockState(AT), null, world, AT, player).getItem(), "pick block gives bamboo");
        clearItems(world);
        world.destroyBlock(AT, true);
        int pots = 0;
        int plants = 0;
        for (EntityItem e : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(AT).grow(2))) {
            pots += e.getItem().getItem() == Items.FLOWER_POT ? e.getItem().getCount() : 0;
            plants += e.getItem().getItem() == bamboo ? e.getItem().getCount() : 0;
            e.setDead();
        }
        c.eq(1, pots, "potted bamboo drops the pot");
        c.eq(1, plants, "and the bamboo");

        world.setBlockState(AT, potted.getDefaultState());
        world.setBlockToAir(AT.down());
        world.neighborChanged(AT, Blocks.AIR, AT.down());
        c.eq(Blocks.AIR, world.getBlockState(AT).getBlock(), "it breaks with nothing under it, as a pot does");
        clearItems(world);

        potPack(c, world, "potted_bamboo");
    }

    /**
     * The potted plants test pack (pottest:potted_plants, a row of stone under today's potted bamboo, crimson fungus,
     * crimson roots, warped fungus, warped roots and poppy) placed with Core's {@code /place template}: each of this
     * mod's pots comes out as its own block, the rest as a real pot, never air. Skipped when the pack is not in
     * config/backportcore/datapacks (it lives outside the repo, as the real-pack tests do).
     */
    private static void potPack(Check c, WorldServer world, String... ours) {
        java.util.List<String> names = java.util.Arrays.asList("potted_bamboo", "potted_crimson_fungus", "potted_crimson_roots",
                "potted_warped_fungus", "potted_warped_roots", "potted_poppy");
        com.exiledradio.backportcore.mcfunction.Engine engine = com.exiledradio.backportcore.mcfunction.Engine.get();
        java.io.InputStream pack = com.exiledradio.backportcore.structure.DataPacks.open("data/pottest/structures/potted_plants.nbt");
        if (pack != null) {
            try {
                pack.close();
            } catch (java.io.IOException ignored) {
                // only looking
            }
        }
        if (engine == null || pack == null) {
            LOG.warn("SELFTEST potpack skipped: the potted plants test pack is not installed");
            return;
        }
        BlockPos at = PACK_AT;
        world.getChunkProvider().provideChunk(at.getX() >> 4, at.getZ() >> 4);
        int placed = engine.run(com.exiledradio.backportcore.mcfunction.Source.server(world.getMinecraftServer()),
                "place template pottest:potted_plants " + at.getX() + " " + at.getY() + " " + at.getZ());
        if (!c.ok(placed == 1, "/place template pottest:potted_plants places the test pack's structure")) {
            return;
        }
        java.util.List<String> mine = java.util.Arrays.asList(ours);
        for (int x = 0; x < names.size(); x++) {
            String name = names.get(x);
            Block got = world.getBlockState(at.add(x, 1, 0)).getBlock();
            if (mine.contains(name)) {
                c.eq(MOD_ID + ":" + name, String.valueOf(got.getRegistryName()), "the pack's minecraft:" + name + " is ours");
            } else {
                c.ok(got != Blocks.AIR && String.valueOf(got.getRegistryName()).matches(".*:(flower_pot|" + name + ")"),
                        "the pack's minecraft:" + name + " is a pot (got " + got.getRegistryName() + ")");
            }
        }
        net.minecraft.tileentity.TileEntity poppy = world.getTileEntity(at.add(5, 1, 0));
        c.ok(poppy instanceof net.minecraft.tileentity.TileEntityFlowerPot
                && ((net.minecraft.tileentity.TileEntityFlowerPot) poppy).getFlowerItemStack().getItem() == Item.getItemFromBlock(Blocks.RED_FLOWER),
                "and its minecraft:potted_poppy is 1.12.2's pot with a poppy");
    }

    private static void clearItems(WorldServer world) {
        for (EntityItem e : world.getEntitiesWithinAABB(EntityItem.class, new AxisAlignedBB(AT).grow(2))) {
            e.setDead();
        }
    }

    private static EntityPlayerMP player(WorldServer world) {
        EntityPlayerMP player = new EntityPlayerMP(world.getMinecraftServer(), world,
                new GameProfile(UUID.nameUUIDFromBytes("vpselftest:pottedbamboo".getBytes()), "PottedBamboo"),
                new PlayerInteractionManager(world));
        NetworkManager manager = new NetworkManager(EnumPacketDirection.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(manager);
        player.connection = new NetHandlerPlayServer(world.getMinecraftServer(), manager, player);
        player.interactionManager.setGameType(GameType.SURVIVAL);
        player.setPosition(AT.getX() + 0.5, AT.getY(), AT.getZ() + 2.5);
        return player;
    }
}

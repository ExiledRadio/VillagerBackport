package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.GuiHandler;
import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.block.ContainerFletchingTable;
import com.exiledradio.villagerbackport.client.GuiFletchingTable;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;

/**
 * The fletching table's screen, for {@code gradlew runClient -Pselftest=clientfletching}: a flat creative world, a
 * table opened on its Saw tab, then its Arrows tab empty and filled, photographed into {@code run/vpfletching/screenshots}.
 * Logs {@code CLIENT SELFTEST DONE}.
 */
@SideOnly(Side.CLIENT)
public final class ClientFletchingTest {

    private static final String WORLD = "vp-fletching-selftest";

    private int phase;
    private int ticks;
    private int pass;
    private int fail;
    private File shots;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientFletchingTest());
        VillagerBackport.LOGGER.info("CLIENT SELFTEST fletching registered");
    }

    private void ok(boolean condition, String what) {
        if (condition) {
            this.pass++;
            VillagerBackport.LOGGER.info("CLIENT SELFTEST ok {}", what);
        } else {
            this.fail++;
            VillagerBackport.LOGGER.error("CLIENT SELFTEST FAIL {}", what);
        }
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && ++this.ticks >= 100) {
                this.shots = new File(mc.gameDir, "vpfletching");
                FileUtils.deleteQuietly(new File(this.shots, "screenshots"));
                this.shots.mkdirs();
                this.phase = 1;
                this.ticks = 0;
                FileUtils.deleteQuietly(new File(new File(mc.gameDir, "saves"), WORLD));
                mc.gameSettings.pauseOnLostFocus = false;
                mc.gameSettings.guiScale = 3;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1L, GameType.CREATIVE, false, false, WorldType.FLAT));
            } else if (this.phase == 1 && ++this.ticks > 2400) {
                ok(false, "the test world never opened");
                finish(mc);
            } else if (this.phase == 1 && mc.world != null && mc.player != null && mc.getIntegratedServer() != null && this.ticks >= 100) {
                this.phase = 2;
                this.ticks = 0;
                final WorldServer ws = mc.getIntegratedServer().worlds[0];
                mc.getIntegratedServer().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        open(ws);
                    }
                });
            } else if (this.phase == 2 && ++this.ticks == 40) {
                ok(mc.currentScreen instanceof GuiFletchingTable, "the fletching table screen opened: " + mc.currentScreen);
                VillagerBackport.LOGGER.info("CLIENT SELFTEST 1.19.3 creative tabs (Core's look): {}",
                        com.exiledradio.backportcore.creative.client.ModernTabs.active());
                shot("saw.png");
                pick(mc, ContainerFletchingTable.TAB_ARROWS);
            } else if (this.phase == 2 && this.ticks == 70) {
                ContainerFletchingTable table = (ContainerFletchingTable) mc.player.openContainer;
                ok(table.getTab() == ContainerFletchingTable.TAB_ARROWS, "the Arrows tab is picked");
                shot("arrows_empty.png");
                final WorldServer ws = mc.getIntegratedServer().worlds[0];
                mc.getIntegratedServer().addScheduledTask(new Runnable() {
                    @Override
                    public void run() {
                        fill(ws);
                    }
                });
            } else if (this.phase == 2 && this.ticks == 100) {
                ContainerFletchingTable table = (ContainerFletchingTable) mc.player.openContainer;
                ok(table.getSlot(table.arrowResultIndex()).getHasStack(), "the filled Arrows tab shows a result");
                shot("arrows_filled.png");
            } else if (this.phase == 2 && this.ticks > 110) {
                finish(mc);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    private static void pick(Minecraft mc, int tab) {
        ContainerFletchingTable table = (ContainerFletchingTable) mc.player.openContainer;
        int id = ContainerFletchingTable.BUTTON_TAB + tab;
        table.enchantItem(mc.player, id);
        mc.playerController.sendEnchantPacket(table.windowId, id);
    }

    /** A table at the player's feet, opened for them. */
    private static void open(WorldServer ws) {
        EntityPlayerMP player = ws.getMinecraftServer().getPlayerList().getPlayers().get(0);
        BlockPos pos = new BlockPos(player).north(2);
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(VillagerBackport.MOD_ID, "fletching_table"));
        ws.setBlockState(pos, block.getDefaultState());
        player.openGui(VillagerBackport.instance, GuiHandler.FLETCHING, ws, pos.getX(), pos.getY(), pos.getZ());
    }

    /** Flint, a stick and a feather in the three slots. */
    private static void fill(WorldServer ws) {
        EntityPlayerMP player = ws.getMinecraftServer().getPlayerList().getPlayers().get(0);
        ContainerFletchingTable table = (ContainerFletchingTable) player.openContainer;
        table.arrowSlot(0).putStack(new ItemStack(Items.FLINT, 3));
        table.arrowSlot(1).putStack(new ItemStack(Items.STICK, 3));
        table.arrowSlot(2).putStack(new ItemStack(Items.FEATHER, 3));
        table.onCraftMatrixChanged(table.arrowSlot(0).inventory);
        table.detectAndSendChanges();
    }

    private void shot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(this.shots, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
        File f = new File(new File(this.shots, "screenshots"), name);
        ok(f.isFile() && f.length() > 1000, "saved " + name);
    }

    private void finish(Minecraft mc) {
        this.phase = 3;
        VillagerBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.pass, this.fail);
        mc.shutdown();
    }
}

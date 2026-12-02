package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.data.VillagerTradeData;
import com.exiledradio.villagerbackport.job.Employment;
import com.exiledradio.villagerbackport.job.JobSiteRegistry;
import com.exiledradio.villagerbackport.trade.TradeTables;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.ContainerMerchant;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * {@code gradlew runClient -Pselftest=clientvillagenames}, with Village Names in {@code eclipse/mods}: in a flat
 * world, a villager of every job at levels 1 and 5 lives for three seconds and is then right-clicked through the
 * client's own controller (the packets a mouse click sends). Each must open the trade screen. The level 1 and 5
 * farmers are photographed into {@code eclipse/vpvillagenames/screenshots}. Logs {@code CLIENT SELFTEST DONE}.
 */
@SideOnly(Side.CLIENT)
public final class ClientVillageNamesTest {

    private static final String WORLD = "vp-villagenames-selftest";
    private static final int LIVE = 60;

    private final List<String[]> cases = new ArrayList<String[]>();
    private int phase;
    private int ticks;
    private int index;
    private volatile int villagerId = -1;
    private int pass;
    private int fail;
    private File shots;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientVillageNamesTest());
        VillagerBackport.LOGGER.info("CLIENT SELFTEST villagenames registered");
    }

    private boolean ok(boolean condition, String what) {
        if (condition) {
            this.pass++;
            VillagerBackport.LOGGER.info("CLIENT SELFTEST ok {}", what);
        } else {
            this.fail++;
            VillagerBackport.LOGGER.error("CLIENT SELFTEST FAIL {}", what);
        }
        return condition;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        final Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END || this.phase == 3) {
            return;
        }
        try {
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && ++this.ticks >= 100) {
                ok(true, "Village Names installed: " + Loader.isModLoaded("villagenames"));
                Set<String> careers = new LinkedHashSet<String>();
                for (Block block : JobSiteRegistry.allSites()) {
                    careers.add(JobSiteRegistry.careerForBlock(block));
                }
                for (String career : careers) {
                    this.cases.add(new String[]{career, "1"});
                    this.cases.add(new String[]{career, "5"});
                }
                this.shots = new File(mc.gameDir, "vpvillagenames");
                FileUtils.deleteQuietly(new File(this.shots, "screenshots"));
                this.shots.mkdirs();
                this.phase = 1;
                this.ticks = 0;
                FileUtils.deleteQuietly(new File(new File(mc.gameDir, "saves"), WORLD));
                mc.gameSettings.pauseOnLostFocus = false;
                mc.gameSettings.guiScale = 3;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1L, GameType.SURVIVAL, false, false, WorldType.FLAT));
            } else if (this.phase == 1 && ++this.ticks > 2400) {
                ok(false, "the test world never opened");
                finish(mc);
            } else if (this.phase == 1 && mc.world != null && mc.player != null && mc.getIntegratedServer() != null && this.ticks >= 100) {
                this.phase = 2;
                this.ticks = 0;
                spawnNext(mc);
            } else if (this.phase == 2) {
                step(mc);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    private void step(Minecraft mc) {
        String[] c = this.cases.get(this.index);
        String what = c[0] + " " + c[1];
        ++this.ticks;
        if (this.ticks == LIVE) {
            Entity target = this.villagerId < 0 ? null : mc.world.getEntityByID(this.villagerId);
            if (!ok(target instanceof EntityVillager, what + ": the villager is on the client")) {
                next(mc);
                return;
            }
            mc.playerController.interactWithEntity(mc.player, target, EnumHand.MAIN_HAND);
        } else if (this.ticks == LIVE + 20) {
            ok(mc.currentScreen != null && mc.player.openContainer instanceof ContainerMerchant,
                    what + ": the click opened the trade screen (" + (mc.currentScreen == null ? "none" : mc.currentScreen.getClass().getSimpleName()) + ")");
            if ("farmer".equals(c[0])) {
                String name = "farmer_" + c[1] + ".png";
                ScreenShotHelper.saveScreenshot(this.shots, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
            }
        } else if (this.ticks == LIVE + 25) {
            mc.player.closeScreen();
        } else if (this.ticks == LIVE + 30) {
            next(mc);
        }
    }

    private void next(Minecraft mc) {
        final int dead = this.villagerId;
        final WorldServer ws = mc.getIntegratedServer().worlds[0];
        mc.getIntegratedServer().addScheduledTask(new Runnable() {
            @Override
            public void run() {
                Entity e = ws.getEntityByID(dead);
                if (e != null) {
                    e.setDead();
                }
            }
        });
        this.ticks = 0;
        if (++this.index >= this.cases.size()) {
            finish(mc);
        } else {
            spawnNext(mc);
        }
    }

    /** The case's villager two blocks in front of the player, hired and levelled, on the server thread. */
    private void spawnNext(Minecraft mc) {
        this.villagerId = -1;
        final String career = this.cases.get(this.index)[0];
        final int level = Integer.parseInt(this.cases.get(this.index)[1]);
        final WorldServer ws = mc.getIntegratedServer().worlds[0];
        mc.getIntegratedServer().addScheduledTask(new Runnable() {
            @Override
            public void run() {
                EntityPlayerMP player = ws.getMinecraftServer().getPlayerList().getPlayers().get(0);
                EntityVillager villager = new EntityVillager(ws);
                villager.setLocationAndAngles(player.posX, player.posY, player.posZ - 2, 0, 0);
                villager.setNoAI(true);
                ws.spawnEntity(villager);
                Employment.assign(villager, career, false);
                VillagerTradeData.setXp(villager, 1);
                for (int tier = 2; tier <= level; tier++) {
                    TradeTables.unlockTier(villager, tier);
                    VillagerTradeData.setAppliedLevel(villager, tier);
                }
                villagerId = villager.getEntityId();
            }
        });
    }

    private void finish(Minecraft mc) {
        this.phase = 3;
        VillagerBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.pass, this.fail);
        mc.shutdown();
    }
}

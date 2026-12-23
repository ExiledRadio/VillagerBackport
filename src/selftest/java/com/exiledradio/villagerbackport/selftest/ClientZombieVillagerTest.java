package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.client.VillagerLevelCache;
import com.exiledradio.villagerbackport.compat.VillagerAccess;
import com.exiledradio.villagerbackport.flora.Mooshrooms;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.EntityZombie;
import net.minecraft.entity.monster.EntityZombieVillager;
import net.minecraft.entity.passive.EntityMooshroom;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.EnumDifficulty;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.common.registry.VillagerRegistry;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.HashMap;
import java.util.Map;

/**
 * Zombie villagers in 1.14's clothes and the brown mooshroom beside the red, for
 * {@code gradlew runClient -Pselftest=clientzombievillagers}: pictures in {@code zombievillagers/screenshots}, and what the
 * client was told of each. With Tricky Trials' dev jar in the run's mods folder both mooshrooms have a muzzle.
 */
@SideOnly(Side.CLIENT)
public final class ClientZombieVillagerTest {

    private static final String WORLD = "vp-zombievillagers-selftest";
    private static final String[] TYPES = {"plains", "desert", "jungle", "savanna", "snow", "swamp", "taiga"};

    private int phase;
    private int ticks;
    private int pass;
    private int fail;
    private File shots;
    /** Entity numbers and what each should wear: career, type. */
    private static final Map<Integer, String> WANT = new HashMap<Integer, String>();
    private static volatile int bitten;
    private static double bx;
    private static double by;
    private static double bz;

    public static void register() {
        HandsOff.start();
        MinecraftForge.EVENT_BUS.register(new ClientZombieVillagerTest());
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
        mc.inGameHasFocus = false;
        try {
            this.ticks++;
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && this.ticks >= 100) {
                this.shots = new File(mc.gameDir, "zombievillagers");
                FileUtils.deleteQuietly(this.shots);
                this.shots.mkdirs();
                next();
                FileUtils.deleteQuietly(new File(new File(mc.gameDir, "saves"), WORLD));
                mc.gameSettings.pauseOnLostFocus = false;
                mc.gameSettings.gammaSetting = 1.0F;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1L, GameType.CREATIVE, false, false, WorldType.FLAT));
            } else if (this.phase == 1 && this.ticks > 2400) {
                ok(false, "the test world never opened");
                finish(mc);
            } else if (this.phase == 1 && mc.world != null && mc.player != null && mc.currentScreen == null && this.ticks >= 100) {
                next();
                final WorldServer ws = mc.getIntegratedServer().worlds[0];
                mc.getIntegratedServer().addScheduledTask(() -> spawn(ws));
            } else if (this.phase == 2 && this.ticks == 80) {
                mc.gameSettings.hideGUI = true;
                for (Map.Entry<Integer, String> e : WANT.entrySet()) {
                    net.minecraft.entity.Entity z = mc.world.getEntityByID(e.getKey());
                    String is = z == null ? "not there" : VillagerLevelCache.career(z) + " " + VillagerLevelCache.type(z);
                    ok(e.getValue().equals(is), "zombie villager " + e.getKey() + " wears " + e.getValue() + ": " + is);
                }
                ok(bitten == 1, "the bitten villager stood up as one zombie villager: " + bitten);
            } else if (this.phase == 2 && this.ticks == 100) {
                shot("front.png");
                look(mc, -9.0D, 1.2D, 0.5D, -40.0F);
            } else if (this.phase == 2 && this.ticks == 130) {
                shot("side.png");
                look(mc, 1.0D, 1.6D, 12.5D, 180.0F);
            } else if (this.phase == 2 && this.ticks == 160) {
                shot("back.png");
                look(mc, 11.5D, 1.0D, -1.0D, 0.0F);
            } else if (this.phase == 2 && this.ticks == 190) {
                shot("mooshrooms.png");
                look(mc, 9.0D, 1.0D, 0.0D, -45.0F);
            } else if (this.phase == 2 && this.ticks == 220) {
                shot("mooshrooms-side.png");
                finish(mc);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    private void next() {
        this.phase++;
        this.ticks = 0;
    }

    private static void look(Minecraft mc, final double x, final double y, final double z, final float yaw) {
        mc.getIntegratedServer().addScheduledTask(() -> mc.getIntegratedServer().getPlayerList().getPlayers().get(0)
                .connection.setPlayerLocation(bx + x, by + y, bz + z, yaw, 12.0F));
    }

    private static void spawn(WorldServer ws) {
        net.minecraft.entity.player.EntityPlayerMP player = ws.getMinecraftServer().getPlayerList().getPlayers().get(0);
        ws.getMinecraftServer().setDifficultyForAllWorlds(EnumDifficulty.HARD);
        ws.getGameRules().setOrCreateGameRule("doMobSpawning", "false");
        ws.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
        ws.setWorldTime(18000L);
        player.addPotionEffect(new net.minecraft.potion.PotionEffect(net.minecraft.init.MobEffects.NIGHT_VISION, 99999, 0, false, false));
        bx = Math.floor(player.posX) + 0.5D;
        by = Math.floor(player.posY);
        bz = Math.floor(player.posZ) + 0.5D;
        player.capabilities.isFlying = true;
        player.sendPlayerAbilities();
        player.connection.setPlayerLocation(bx, by + 1.5D, bz - 3.0D, 0.0F, 14.0F);
        // Every vanilla profession's first career, each in another biome's clothes.
        String[] professions = {"farmer", "librarian", "priest", "smith", "butcher", "nitwit", "farmer"};
        for (int i = 0; i < professions.length; i++) {
            one(ws, professions[i], i == 6 ? 4 : 1, TYPES[i], -5.0D + i * 1.5D, 4.0D, false, false);
        }
        one(ws, "farmer", 1, "snow", 5.5D, 4.0D, true, false);
        one(ws, "librarian", 1, "plains", 7.0D, 4.0D, false, true);
        // A cleric bitten by a zombie on Hard keeps its clothes.
        EntityVillager cleric = new EntityVillager(ws);
        cleric.setProfession(profession("priest"));
        place(cleric, 0.0D, 6.5D);
        ws.spawnEntity(cleric);
        cleric.setProfession(profession("priest"));
        VillagerAccess.setCareerId(cleric, 1);
        VillagerAccess.setCareerLevel(cleric, 1);
        com.exiledradio.villagerbackport.data.VillagerTypes.set(cleric, "taiga");
        com.exiledradio.villagerbackport.data.VillagerTradeData.setAppliedLevel(cleric, 5);
        EntityZombie zombie = new EntityZombie(ws);
        zombie.setLocationAndAngles(bx, by, bz + 7.0D, 0.0F, 0.0F);
        cleric.attackEntityFrom(DamageSource.causeMobDamage(zombie), 1000.0F);
        for (net.minecraft.entity.Entity e : ws.loadedEntityList) {
            if (e instanceof EntityZombieVillager && !WANT.containsKey(e.getEntityId())) {
                bitten++;
                ((EntityLiving) e).setNoAI(true);
                WANT.put(e.getEntityId(), "1 taiga");
            }
        }
        EntityMooshroom red = new EntityMooshroom(ws);
        place(red, 10.5D, 3.0D);
        ws.spawnEntity(red);
        EntityMooshroom brown = new EntityMooshroom(ws);
        place(brown, 12.5D, 3.0D);
        Mooshrooms.setBrown(brown, true);
        ws.spawnEntity(brown);
    }

    private static VillagerRegistry.VillagerProfession profession(String name) {
        return net.minecraftforge.fml.common.registry.ForgeRegistries.VILLAGER_PROFESSIONS.getValue(
                new net.minecraft.util.ResourceLocation("minecraft", name));
    }

    private static void one(WorldServer ws, String profession, int career, String type, double x, double z, boolean baby, boolean helmet) {
        EntityZombieVillager e = new EntityZombieVillager(ws);
        e.setForgeProfession(profession(profession));
        NBTTagCompound look = new NBTTagCompound();
        look.setString("Type", type);
        look.setString("Profession", "minecraft:" + profession);
        look.setInteger("CareerId", career);
        e.getEntityData().setTag("ZombieVillagerLook", look);
        e.setChild(baby);
        if (helmet) {
            e.setItemStackToSlot(EntityEquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            e.setItemStackToSlot(EntityEquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SHOVEL));
        }
        place(e, x, z);
        ws.spawnEntity(e);
        WANT.put(e.getEntityId(), career + " " + type);
    }

    private static void place(EntityLiving e, double x, double z) {
        e.setLocationAndAngles(bx + x, by, bz + z, 180.0F, 0.0F);
        e.rotationYawHead = 180.0F;
        e.renderYawOffset = 180.0F;
        e.setNoAI(true);
        e.enablePersistence();
    }

    private void shot(String name) {
        Minecraft mc = Minecraft.getMinecraft();
        ScreenShotHelper.saveScreenshot(this.shots, name, mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
    }

    private void finish(Minecraft mc) {
        this.phase = 3;
        VillagerBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.pass, this.fail);
        mc.shutdown();
    }
}

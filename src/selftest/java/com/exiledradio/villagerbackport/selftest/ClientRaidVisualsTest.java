package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.client.CrossbowPose;
import com.exiledradio.villagerbackport.client.IllagerHeads;
import com.exiledradio.villagerbackport.crossbow.CrossbowContent;
import com.exiledradio.villagerbackport.illager.EntityPillager;
import com.exiledradio.villagerbackport.raid.OminousBanner;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.model.ModelPlayer;
import net.minecraft.client.renderer.entity.Render;
import net.minecraft.client.renderer.entity.RenderLivingBase;
import net.minecraft.client.renderer.entity.layers.LayerCustomHead;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.monster.AbstractIllager;
import net.minecraft.entity.monster.EntityEvoker;
import net.minecraft.entity.monster.EntityIllusionIllager;
import net.minecraft.entity.monster.EntityVindicator;
import net.minecraft.init.Items;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.List;

/**
 * Raid captains' banners and the player's crossbow poses, for {@code gradlew runClient -Pselftest=clientraids}: at the
 * title screen, every illager renderer draws head items and the crossbow poses carry current Java's numbers; then in a
 * flat creative world, captains spawned with the ominous banner and one given it later reach the client wearing it, and
 * the captains, the charging pose (third and first person) and the holding pose are photographed into
 * {@code run/vpraids/screenshots}. Logs {@code CLIENT SELFTEST DONE}.
 */
@SideOnly(Side.CLIENT)
public final class ClientRaidVisualsTest {

    private static final String WORLD = "vp-raids-selftest";
    private static final float PI = (float) Math.PI;

    private int phase;
    private int ticks;
    private int pass;
    private int fail;
    private int posed;
    private File shots;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientRaidVisualsTest());
        VillagerBackport.LOGGER.info("CLIENT SELFTEST raids registered");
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

    private static boolean near(float a, float b) {
        return Math.abs(a - b) < 1.0E-4F;
    }

    @SubscribeEvent
    public void onTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        mc.inGameHasFocus = false;
        try {
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && ++this.ticks >= 100) {
                this.shots = new File(mc.gameDir, "vpraids");
                FileUtils.deleteQuietly(new File(this.shots, "screenshots"));
                this.shots.mkdirs();
                titleScreen(mc);
                this.phase = 1;
                this.ticks = 0;
                FileUtils.deleteQuietly(new File(new File(mc.gameDir, "saves"), WORLD));
                mc.gameSettings.pauseOnLostFocus = false;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(1L, GameType.CREATIVE, false, false, WorldType.FLAT));
            } else if (this.phase == 1 && ++this.ticks > 2400) {
                ok(false, "the test world never opened");
                finish(mc);
            } else if (this.phase == 1 && mc.world != null && mc.player != null && mc.getIntegratedServer() != null && this.ticks >= 100) {
                this.phase = 2;
                this.ticks = 0;
                final WorldServer ws = mc.getIntegratedServer().worlds[0];
                mc.getIntegratedServer().addScheduledTask(() -> spawn(ws));
            } else if (this.phase == 2) {
                world(mc, ++this.ticks);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    private void titleScreen(Minecraft mc) throws Exception {
        // 1.14's IllagerRenderer has a head layer; 1.12.2's illager renderers do not, so the banner was never drawn.
        for (Class<? extends Entity> type : new Class[]{EntityVindicator.class, EntityEvoker.class, EntityIllusionIllager.class,
                EntityPillager.class}) {
            Render<Entity> render = mc.getRenderManager().getEntityClassRenderObject(type);
            ok(IllagerHeads.install(render) && hasHeadLayer(render), "the " + type.getSimpleName() + " renderer draws head items ("
                    + (render == null ? null : render.getClass().getName()) + ")");
        }

        // AvatarRenderer.getArmPose, crossbow part.
        ItemStack empty = new ItemStack(CrossbowContent.crossbow);
        ItemStack loaded = charged();
        ok(CrossbowPose.pose(loaded, false, false) == CrossbowPose.Pose.HOLD, "a loaded crossbow is held up");
        ok(CrossbowPose.pose(loaded, true, false) == CrossbowPose.Pose.NONE, "but not while the arm swings");
        ok(CrossbowPose.pose(empty, false, true) == CrossbowPose.Pose.CHARGE, "an empty one in use is charged");
        ok(CrossbowPose.pose(empty, false, false) == CrossbowPose.Pose.NONE, "an empty one not in use has no pose");
        ok(CrossbowPose.pose(new ItemStack(Items.BOW), false, true) == CrossbowPose.Pose.NONE, "a bow is not a crossbow");
        ok(CrossbowPose.active(), "the poses run on Backport Core's player model hook (not Mo' Bends' fallback)");

        // AnimationUtils.animateCrossbowHold, right-handed, at age 0 (no bob).
        ModelPlayer model = new ModelPlayer(0.0F, false);
        model.bipedHead.rotateAngleX = 0.2F;
        model.bipedHead.rotateAngleY = 0.3F;
        CrossbowPose.arms(model, CrossbowPose.Pose.HOLD, true, 0.0F, 25.0F, 0.0F);
        ok(near(model.bipedRightArm.rotateAngleY, -0.3F + 0.3F) && near(model.bipedLeftArm.rotateAngleY, 0.6F + 0.3F)
                && near(model.bipedRightArm.rotateAngleX, -PI / 2.0F + 0.2F + 0.1F) && near(model.bipedLeftArm.rotateAngleX, -1.5F + 0.2F),
                "hold, right hand: 26.x's numbers (" + model.bipedRightArm.rotateAngleX + ", " + model.bipedLeftArm.rotateAngleX + ")");
        CrossbowPose.arms(model, CrossbowPose.Pose.HOLD, false, 0.0F, 25.0F, 0.0F);
        ok(near(model.bipedLeftArm.rotateAngleY, 0.3F + 0.3F) && near(model.bipedRightArm.rotateAngleY, -0.6F + 0.3F),
                "hold, left hand: mirrored");

        // AnimationUtils.animateCrossbowCharge: start, half and full draw.
        CrossbowPose.arms(model, CrossbowPose.Pose.CHARGE, true, 0.0F, 25.0F, 0.0F);
        ok(near(model.bipedRightArm.rotateAngleY, -0.8F) && near(model.bipedRightArm.rotateAngleX, -0.97079635F)
                && near(model.bipedLeftArm.rotateAngleY, 0.4F) && near(model.bipedLeftArm.rotateAngleX, -0.97079635F), "charge: start");
        CrossbowPose.arms(model, CrossbowPose.Pose.CHARGE, true, 12.5F, 25.0F, 0.0F);
        ok(near(model.bipedLeftArm.rotateAngleY, 0.625F) && near(model.bipedLeftArm.rotateAngleX, (-0.97079635F - PI / 2.0F) / 2.0F),
                "charge: half way the pulling hand is half way back");
        CrossbowPose.arms(model, CrossbowPose.Pose.CHARGE, true, 40.0F, 25.0F, 0.0F);
        ok(near(model.bipedLeftArm.rotateAngleY, 0.85F) && near(model.bipedLeftArm.rotateAngleX, -PI / 2.0F), "charge: drawn, and no further");
        CrossbowPose.arms(model, CrossbowPose.Pose.CHARGE, false, 0.0F, 25.0F, 0.0F);
        ok(near(model.bipedLeftArm.rotateAngleY, 0.8F) && near(model.bipedRightArm.rotateAngleY, -0.4F), "charge, left hand: mirrored");
        model.isSneak = true;
        CrossbowPose.arms(model, CrossbowPose.Pose.CHARGE, true, 0.0F, 25.0F, 0.0F);
        ok(near(model.bipedRightArm.rotateAngleX, -0.97079635F + 0.4F), "crouching adds 0.4 after the pose, as 26.x does");
    }

    private static boolean hasHeadLayer(Render<?> render) throws Exception {
        if (!(render instanceof RenderLivingBase)) {
            return false;
        }
        List<?> layers = (List<?>) ReflectionHelper.findField(RenderLivingBase.class, "layerRenderers", "field_177097_h").get(render);
        for (Object layer : layers) {
            if (layer instanceof LayerCustomHead) {
                return true;
            }
        }
        return false;
    }

    /** A crossbow loaded with an arrow, in 1.14's own tags. */
    private static ItemStack charged() {
        ItemStack stack = new ItemStack(CrossbowContent.crossbow);
        NBTTagCompound tag = new NBTTagCompound();
        tag.setBoolean("Charged", true);
        NBTTagList projectiles = new NBTTagList();
        projectiles.appendTag(new ItemStack(Items.ARROW).writeToNBT(new NBTTagCompound()));
        tag.setTag("ChargedProjectiles", projectiles);
        stack.setTagCompound(tag);
        return stack;
    }

    private static double bx;
    private static double by;
    private static double bz;
    private static EntityPillager late;

    /** Captains in a row ahead of the player, facing it; and one pillager that becomes a captain after it is sent. */
    private static void spawn(WorldServer ws) {
        net.minecraft.entity.player.EntityPlayerMP player = ws.getMinecraftServer().getPlayerList().getPlayers().get(0);
        bx = Math.floor(player.posX) + 0.5D;
        by = Math.floor(player.posY);
        bz = Math.floor(player.posZ) + 0.5D;
        player.capabilities.isFlying = true;
        player.sendPlayerAbilities();
        player.connection.setPlayerLocation(bx, by + 1.0D, bz - 4.0D, 0.0F, 15.0F);
        EntityPillager pillager = new EntityPillager(ws);
        pillager.becomeCaptain();
        pillager.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(CrossbowContent.crossbow));
        place(ws, pillager, -2.25D);
        place(ws, banner(new EntityVindicator(ws)), -0.75D);
        place(ws, banner(new EntityEvoker(ws)), 0.75D);
        late = new EntityPillager(ws);
        place(ws, late, 2.25D);
    }

    private static EntityLiving banner(EntityLiving raider) {
        raider.setItemStackToSlot(EntityEquipmentSlot.HEAD, OminousBanner.create());
        return raider;
    }

    private static void place(WorldServer ws, EntityLiving e, double x) {
        e.setLocationAndAngles(bx + x, by, bz + 1.0D, 180.0F, 0.0F);
        e.rotationYawHead = 180.0F;
        e.renderYawOffset = 180.0F;
        e.setNoAI(true);
        e.enablePersistence();
        ws.spawnEntity(e);
    }

    private void world(Minecraft mc, int t) {
        if (t == 40) {
            // Equipment set on the server after the client was sent the entity must follow it there.
            mc.getIntegratedServer().addScheduledTask(() -> late.becomeCaptain());
        } else if (t == 100) {
            mc.gameSettings.hideGUI = true;
            int illagers = 0;
            int bannered = 0;
            for (Entity e : mc.world.loadedEntityList) {
                if (e instanceof AbstractIllager) {
                    illagers++;
                    if (OminousBanner.isOminous(((AbstractIllager) e).getItemStackFromSlot(EntityEquipmentSlot.HEAD))) {
                        bannered++;
                    }
                }
            }
            ok(illagers == 4 && bannered == 4, "every captain's banner reached the client, the late one too: " + bannered + " of " + illagers);
        } else if (t == 120) {
            shot("captains.png");
            // The player, drawn from the front, drawing an empty crossbow in the main hand.
            mc.gameSettings.thirdPersonView = 2;
            mc.player.rotationPitch = 0.0F;
            mc.player.setHeldItem(EnumHand.MAIN_HAND, new ItemStack(CrossbowContent.crossbow));
            mc.player.setHeldItem(EnumHand.OFF_HAND, ItemStack.EMPTY);
            // Held down, as a player does: the client stops using an item as soon as the use key is up.
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), true);
            mc.player.setActiveHand(EnumHand.MAIN_HAND);
            this.posed = CrossbowPose.posed;
        } else if (t == 130) {
            ok(mc.player.isHandActive() && CrossbowPose.posed > this.posed + 5,
                    "the charging pose is drawn on the player while the use key is held: " + (CrossbowPose.posed - this.posed));
            shot("charge_third_person_start.png");
        } else if (t == 150) {
            shot("charge_third_person_drawn.png");
            mc.gameSettings.thirdPersonView = 0;
            // F1 hides the hand too: the first-person shots need the GUI on.
            mc.gameSettings.hideGUI = false;
        } else if (t == 160) {
            shot("charge_first_person.png");
            mc.gameSettings.hideGUI = true;
            net.minecraft.client.settings.KeyBinding.setKeyBindState(mc.gameSettings.keyBindUseItem.getKeyCode(), false);
            mc.player.resetActiveHand();
            mc.player.setHeldItem(EnumHand.MAIN_HAND, charged());
            mc.gameSettings.thirdPersonView = 2;
            this.posed = CrossbowPose.posed;
        } else if (t == 175) {
            ok(CrossbowPose.posed > this.posed, "the holding pose is drawn on the player: " + (CrossbowPose.posed - this.posed));
            shot("hold_third_person.png");
            mc.gameSettings.thirdPersonView = 1;
        } else if (t == 185) {
            shot("hold_third_person_back.png");
            mc.gameSettings.thirdPersonView = 0;
            mc.gameSettings.hideGUI = false;
        } else if (t == 195) {
            shot("hold_first_person.png");
            finish(mc);
        }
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

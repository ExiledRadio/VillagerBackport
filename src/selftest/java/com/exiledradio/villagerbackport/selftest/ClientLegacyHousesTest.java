package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.village.modern.MapGenModernVillage;

import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldServer;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraft.world.gen.ChunkGeneratorOverworld;
import net.minecraft.world.gen.structure.MapGenStructure;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureStart;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.ReflectionHelper;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.apache.commons.io.FileUtils;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The inside of 1.12.2's village houses photographed: {@code runClient -Pselftest=clientlegacyhouses}. Opens a new
 * default world with {@code villages.style} LEGACY, finds villages until a library of each rotation and one of each
 * other furnished house has been seen, checks each library's lectern, and writes {@code vplegacyhouses/screenshots}.
 * Logs {@code CLIENT SELFTEST DONE}.
 */
@SideOnly(Side.CLIENT)
public final class ClientLegacyHousesTest {

    private static final String WORLD = "vp-legacyhouses-selftest";

    /** Where the camera stands and looks, in the house's own coordinates, by piece class. */
    private static final Object[][] VIEWS = {
            {"House1", new double[]{1.6, 2.6, 3.7, 6.4, 1.4, 1.2}},
            {"House2", new double[]{6.4, 2.9, -0.8, 8.2, 1.3, 3.5}},
            {"Hall", new double[]{3.0, 2.8, 1.6, 7.2, 1.2, 3.8}},
            {"House3", new double[]{5.5, 2.6, 5.0, 5.5, 1.3, 9.5}},
            {"House4Garden", new double[]{3.4, 2.7, 1.3, 1.4, 1.3, 3.6}},
            {"WoodHut", new double[]{1.5, 2.7, 1.1, 2.0, 1.2, 3.6}},
            {"Church", new double[]{3.4, 2.7, 4.4, 1.4, 1.2, 2.2}},
    };

    private static final class Shot {
        final String name;
        final StructureComponent piece;
        final Vec3d eye;
        final Vec3d look;

        Shot(String name, StructureComponent piece, Vec3d eye, Vec3d look) {
            this.name = name;
            this.piece = piece;
            this.eye = eye;
            this.look = look;
        }
    }

    private final List<Shot> shots = new ArrayList<Shot>();
    private volatile boolean found;
    private int phase;
    private int ticks;
    private int at;
    private int pass;
    private int fail;
    private File out;

    public static void register() {
        ModConfig.villages.style = MapGenModernVillage.Style.LEGACY;
        MinecraftForge.EVENT_BUS.register(new ClientLegacyHousesTest());
        // Out of the way of whoever is using the PC.
        org.lwjgl.opengl.Display.setLocation(-4000, 0);
        VillagerBackport.LOGGER.info("CLIENT SELFTEST legacyhouses registered");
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
        Minecraft mc = Minecraft.getMinecraft();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        try {
            this.ticks++;
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && this.ticks >= 60) {
                this.out = new File(mc.gameDir, "vplegacyhouses");
                FileUtils.deleteQuietly(new File(this.out, "screenshots"));
                this.out.mkdirs();
                FileUtils.deleteQuietly(new File(new File(mc.gameDir, "saves"), WORLD));
                mc.gameSettings.pauseOnLostFocus = false;
                mc.gameSettings.hideGUI = true;
                mc.gameSettings.gammaSetting = 1.0F;
                mc.gameSettings.renderDistanceChunks = 4;
                mc.launchIntegratedServer(WORLD, WORLD, new WorldSettings(4242L, GameType.SPECTATOR, true, false, WorldType.DEFAULT));
                next(1);
            } else if (this.phase == 1 && mc.world != null && mc.player != null && this.ticks >= 60) {
                next(2);
                mc.getIntegratedServer().addScheduledTask(() -> {
                    try {
                        find(mc.getIntegratedServer().getWorld(0));
                    } catch (Throwable t) {
                        VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
                        this.fail++;
                    }
                    this.found = true;
                });
            } else if (this.phase == 2 && this.found) {
                next(3);
                // An open screen that draws nothing: the game never grabs the mouse.
                mc.displayGuiScreen(new GuiScreen() {
                    @Override
                    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
                    }

                    @Override
                    public boolean doesGuiPauseGame() {
                        return false;
                    }
                });
            } else if (this.phase == 3) {
                if (this.at >= this.shots.size()) {
                    finish(mc);
                } else if (this.ticks == 1) {
                    stand(mc, this.shots.get(this.at));
                } else if (this.ticks == 100) {
                    ScreenShotHelper.saveScreenshot(this.out, this.shots.get(this.at).name + ".png", mc.displayWidth, mc.displayHeight, mc.getFramebuffer());
                    this.at++;
                    this.ticks = 0;
                }
            } else if (this.phase > 0 && this.ticks > 6000) {
                ok(false, "stuck in phase " + this.phase);
                finish(mc);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    /** Villagers stand at the workstations, right in front of the camera. */
    @SubscribeEvent
    public void onLiving(RenderLivingEvent.Pre<?> event) {
        event.setCanceled(true);
    }

    @SubscribeEvent
    public void onOverlay(RenderGameOverlayEvent.Pre event) {
        event.setCanceled(event.getType() == RenderGameOverlayEvent.ElementType.ALL);
    }

    private void next(int phase) {
        this.phase = phase;
        this.ticks = 0;
    }

    private void finish(Minecraft mc) {
        VillagerBackport.LOGGER.info("CLIENT SELFTEST DONE pass={} fail={}", this.pass, this.fail);
        this.phase = 99;
        mc.shutdown();
    }

    /** Puts the camera where the shot wants it. */
    private static void stand(Minecraft mc, Shot shot) {
        Vec3d way = shot.look.subtract(shot.eye);
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(way.y, Math.sqrt(way.x * way.x + way.z * way.z)));
        mc.getIntegratedServer().addScheduledTask(() -> {
            WorldServer world = mc.getIntegratedServer().getWorld(0);
            world.setWorldTime(6000L);
            world.getGameRules().setOrCreateGameRule("doDaylightCycle", "false");
            EntityPlayerMP player = mc.getIntegratedServer().getPlayerList().getPlayers().get(0);
            player.capabilities.isFlying = true;
            player.sendPlayerAbilities();
            player.connection.setPlayerLocation(shot.eye.x, shot.eye.y - player.getEyeHeight(), shot.eye.z, yaw, pitch);
        });
    }

    private void find(WorldServer world) throws Exception {
        Set<String> seen = new HashSet<String>();
        int libraries = 0;
        for (int n = 0; n < 40 && (libraries < 4 || seen.size() < VIEWS.length + 3); n++) {
            BlockPos centre = world.findNearestStructure("Village", new BlockPos((n % 7 - 3) * 900, 64, (n / 7 - 3) * 900), false);
            if (centre == null) {
                continue;
            }
            for (int x = -7; x <= 7; x++) {
                for (int z = -7; z <= 7; z++) {
                    world.getChunk((centre.getX() >> 4) + x, (centre.getZ() >> 4) + z);
                }
            }
            Map<?, ?> starts = (Map<?, ?>) ReflectionHelper.findField(MapGenStructure.class, "structureMap")
                    .get(ReflectionHelper.findField(ChunkGeneratorOverworld.class, "villageGenerator")
                            .get(world.getChunkProvider().chunkGenerator));
            for (Object value : new ArrayList<Object>(starts.values())) {
                StructureStart start = (StructureStart) value;
                StructureBoundingBox box = start.getBoundingBox();
                if (!start.isSizeableStructure() || Math.abs(box.minX - centre.getX()) > 100 || Math.abs(box.minZ - centre.getZ()) > 100) {
                    continue;
                }
                for (StructureComponent piece : start.getComponents()) {
                    String kind = piece.getClass().getSimpleName();
                    boolean library = kind.equals("House1");
                    String name = library ? kind + "_" + piece.getCoordBaseMode().getName() : kind;
                    for (Object[] view : VIEWS) {
                        if (view[0].equals(kind) && world.isAreaLoaded(box(piece, true), box(piece, false)) && seen.add(name)) {
                            if (library) {
                                libraries++;
                                library(world, piece, name);
                            }
                            double[] at = (double[]) view[1];
                            this.shots.add(new Shot(name, piece, local(piece, at[0], at[1], at[2]), local(piece, at[3], at[4], at[5])));
                        }
                    }
                }
            }
        }
        ok(libraries == 4, "libraries of all four rotations: " + seen);
    }

    private static BlockPos box(StructureComponent piece, boolean min) {
        StructureBoundingBox box = piece.getBoundingBox();
        return min ? new BlockPos(box.minX, box.minY, box.minZ) : new BlockPos(box.maxX, box.maxY, box.maxZ);
    }

    private void library(WorldServer world, StructureComponent piece, String name) {
        IBlockState lectern = world.getBlockState(new BlockPos(local(piece, 6.5, 1.5, 1.5)));
        IBlockState table = world.getBlockState(new BlockPos(local(piece, 7.5, 1.5, 1.5)));
        ok(lectern.toString().equals("villagerbackport:lectern[facing=" + piece.getCoordBaseMode().getName() + ",has_book=false,powered=false]")
                && table.getBlock() == net.minecraft.init.Blocks.CRAFTING_TABLE,
                name + " at " + piece.getBoundingBox() + ": " + lectern + " beside " + table);
    }

    /** A point in the house's own coordinates (a block's cell runs from its number to the next) in the world. */
    private static Vec3d local(StructureComponent piece, double x, double y, double z) {
        StructureBoundingBox box = piece.getBoundingBox();
        EnumFacing facing = piece.getCoordBaseMode();
        double wx = facing == EnumFacing.WEST ? box.maxX + 1 - z : facing == EnumFacing.EAST ? box.minX + z : box.minX + x;
        double wz = facing == EnumFacing.NORTH ? box.maxZ + 1 - z : facing == EnumFacing.SOUTH ? box.minZ + z : box.minZ + x;
        return new Vec3d(wx, box.minY + y, wz);
    }
}

package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.compat.FutureMc;

import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.world.GameType;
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
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * JEI's stonecutter tabs, for a client with JEI or HEI and {@code -Dvillagerbackport.selftest=clientstonecutterjei}
 * (a jar built with {@code -Pselftest}). In a flat creative world it checks that every stonecutter tab has an icon
 * (its own, or a catalyst JEI can show), that Future MC's page is gone when its block is hidden, and that the
 * stonecutter's uses (U) list the stonecutting page. Then it photographs the stonecutter's uses, stone's uses and
 * the stonecutting page into {@code vpstonecutterjei/screenshots}. Logs {@code CLIENT SELFTEST DONE}.
 *
 * <p>JEI is reached by reflection: this mod compiles against stand-ins that have none of the runtime's types.
 */
@SideOnly(Side.CLIENT)
public final class ClientStonecutterJeiTest {

    private static final String WORLD = "vp-stonecutterjei-selftest";
    private static final String OURS = VillagerBackport.MOD_ID + ".stonecutting";
    private static final String THEIRS = "container.jei.futuremc.stonecutter.name";

    private int phase;
    private int ticks;
    private int pass;
    private int fail;
    private File shots;

    public static void register() {
        MinecraftForge.EVENT_BUS.register(new ClientStonecutterJeiTest());
        VillagerBackport.LOGGER.info("CLIENT SELFTEST stonecutterjei registered");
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
            if (this.phase == 0 && mc.currentScreen instanceof GuiMainMenu && ++this.ticks >= 100) {
                this.shots = new File(mc.gameDir, "vpstonecutterjei");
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
            } else if (this.phase == 1 && mc.world != null && mc.player != null && this.ticks >= 200) {
                this.phase = 2;
                this.ticks = 0;
                check();
                show(focus(stonecutter()));
            } else if (this.phase == 2 && ++this.ticks == 40) {
                shot("stonecutter_uses.png");
                show(focus(new ItemStack(Blocks.STONE)));
            } else if (this.phase == 2 && this.ticks == 80) {
                shot("stone_uses.png");
                if (category(OURS) != null) {
                    Object gui = call(runtime(), "mezz.jei.api.IJeiRuntime", "getRecipesGui");
                    call(gui, "mezz.jei.api.IRecipesGui", "showCategories", Collections.singletonList(OURS));
                }
            } else if (this.phase == 2 && this.ticks == 120) {
                shot("stonecutting_page.png");
                finish(mc);
            }
        } catch (Throwable t) {
            VillagerBackport.LOGGER.error("CLIENT SELFTEST threw", t);
            this.fail++;
            finish(mc);
        }
    }

    private void check() throws ReflectiveOperationException {
        Object registry = registry();
        VillagerBackport.LOGGER.info("CLIENT SELFTEST JEI runtime {}", runtime().getClass().getName());

        Block ourBlock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(VillagerBackport.MOD_ID, "stonecutter"));
        Block theirBlock = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(FutureMc.MOD_ID, "stonecutter"));
        boolean oursShown = ourBlock != null && !FutureMc.isHidden(ourBlock);
        boolean theirsLoaded = FutureMc.isLoaded() && theirBlock != null;
        boolean theirsHidden = theirsLoaded && FutureMc.isHidden(theirBlock);
        VillagerBackport.LOGGER.info("CLIENT SELFTEST ours shown={} Future MC stonecutter loaded={} hidden={}",
                oursShown, theirsLoaded, theirsHidden);

        List<String> visible = new ArrayList<String>();
        @SuppressWarnings("unchecked")
        List<Object> all = (List<Object>) call(registry, "mezz.jei.api.IRecipeRegistry", "getRecipeCategories");
        for (Object category : all) {
            String uid = (String) call(category, "mezz.jei.api.recipe.IRecipeCategory", "getUid");
            visible.add(uid);
            boolean icon = hasIcon(category);
            VillagerBackport.LOGGER.info("CLIENT SELFTEST tab {} icon={}", uid, icon);
            if (uid.toLowerCase().contains("stonecut")) {
                ok(icon, "the " + uid + " tab has an icon");
            }
        }

        ok(visible.contains(OURS) == oursShown, "the stonecutting page is listed exactly when our stonecutter is shown: " + oursShown);
        if (theirsLoaded) {
            boolean expected = !(oursShown && theirsHidden);
            ok(visible.contains(THEIRS) == expected, "Future MC's stonecutter page is listed: " + expected);
        }

        if (oursShown) {
            @SuppressWarnings("unchecked")
            List<Object> uses = (List<Object>) call(registry, "mezz.jei.api.IRecipeRegistry", "getRecipeCategories",
                    focus(stonecutter()));
            List<String> useIds = new ArrayList<String>();
            for (Object category : uses) {
                useIds.add((String) call(category, "mezz.jei.api.recipe.IRecipeCategory", "getUid"));
            }
            VillagerBackport.LOGGER.info("CLIENT SELFTEST stonecutter uses (U): {}", useIds);
            ok(useIds.contains(OURS), "the stonecutter's uses (U) open the stonecutting page");
            ok(!useIds.isEmpty() && useIds.get(0).equals(OURS), "the stonecutting page is the first of its uses");
        }
    }

    /** What JEI's tab draws: the category's icon, else its first catalyst it shows, else only a letter. */
    private boolean hasIcon(Object category) throws ReflectiveOperationException {
        if (call(category, "mezz.jei.api.recipe.IRecipeCategory", "getIcon") != null) {
            return true;
        }
        List<?> catalysts = (List<?>) call(registry(), "mezz.jei.api.IRecipeRegistry", "getRecipeCatalysts", category);
        return !catalysts.isEmpty();
    }

    private ItemStack stonecutter() {
        Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(VillagerBackport.MOD_ID, "stonecutter"));
        if (block != null && !FutureMc.isHidden(block)) {
            return new ItemStack(block);
        }
        return new ItemStack(ForgeRegistries.BLOCKS.getValue(new ResourceLocation(FutureMc.MOD_ID, "stonecutter")));
    }

    private static Object runtime() throws ReflectiveOperationException {
        return Class.forName("mezz.jei.Internal").getMethod("getRuntime").invoke(null);
    }

    private static Object registry() throws ReflectiveOperationException {
        return call(runtime(), "mezz.jei.api.IJeiRuntime", "getRecipeRegistry");
    }

    /** An INPUT focus: what pressing U over the stack shows. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Object focus(ItemStack stack) throws ReflectiveOperationException {
        Class mode = Class.forName("mezz.jei.api.recipe.IFocus$Mode");
        Object input = Enum.valueOf(mode, "INPUT");
        Method create = Class.forName("mezz.jei.api.IRecipeRegistry").getMethod("createFocus", mode, Object.class);
        return create.invoke(registry(), input, stack);
    }

    private static void show(Object focus) throws ReflectiveOperationException {
        Object gui = call(runtime(), "mezz.jei.api.IJeiRuntime", "getRecipesGui");
        Class<?> type = Class.forName("mezz.jei.api.IRecipesGui");
        type.getMethod("show", Class.forName("mezz.jei.api.recipe.IFocus")).invoke(gui, focus);
    }

    /** Calls an interface method by name, matching the one with as many parameters as given. */
    private static Object call(Object target, String type, String name, Object... args) throws ReflectiveOperationException {
        for (Method method : Class.forName(type).getMethods()) {
            if (method.getName().equals(name) && method.getParameterCount() == args.length) {
                Class<?>[] params = method.getParameterTypes();
                boolean fits = true;
                for (int i = 0; i < args.length; i++) {
                    fits &= params[i].isInstance(args[i]);
                }
                if (fits) {
                    return method.invoke(target, args);
                }
            }
        }
        throw new NoSuchMethodException(type + "." + name);
    }

    private static Object category(String uid) throws ReflectiveOperationException {
        return call(registry(), "mezz.jei.api.IRecipeRegistry", "getRecipeCategory", uid);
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

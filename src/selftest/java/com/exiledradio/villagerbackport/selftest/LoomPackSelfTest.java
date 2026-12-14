package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.backportcore.datapack.PackRepository;
import com.exiledradio.backportcore.datapack.registry.DataRegistries;
import com.exiledradio.backportcore.structure.DataPacks;
import com.exiledradio.backportcore.tag.Tags;
import com.exiledradio.villagerbackport.block.BannerPatterns;
import com.exiledradio.villagerbackport.block.ContainerLoom;
import com.exiledradio.villagerbackport.item.ModItems;

import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntityBanner;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fml.common.FMLCommonHandler;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** The loom with a data pack's banner patterns: free ones, and several designs for one pattern item. */
public final class LoomPackSelfTest implements SelfTest {

    private static final String[] FILES = {"pack.mcmeta", "data/vbst/banner_pattern/waves.json", "data/vbst/banner_pattern/sun.json",
            "data/vbst/banner_pattern/moon.json", "data/minecraft/tags/banner_pattern/no_item_required.json",
            "data/minecraft/tags/banner_pattern/pattern_item/flower.json"};
    private static final String[] TEXTS = {"{\"pack\":{\"pack_format\":48,\"description\":\"loom\"}}",
            "{\"asset_id\":\"vbst:waves\",\"translation_key\":\"a\"}", "{\"asset_id\":\"vbst:sun\",\"translation_key\":\"b\"}",
            "{\"asset_id\":\"vbst:moon\",\"translation_key\":\"c\"}", "{\"values\":[\"vbst:waves\"]}", "{\"values\":[\"vbst:moon\",\"vbst:sun\"]}"};

    @Override
    public String name() {
        return "loompack";
    }

    @Override
    public void run(Check c) throws Exception {
        int free = BannerPatterns.freeCount();
        int count = BannerPatterns.count();
        File pack = new File(PackRepository.globalFolder(), "vbst_loom");
        try {
            for (int i = 0; i < FILES.length; i++) {
                File f = new File(pack, FILES[i]);
                f.getParentFile().mkdirs();
                Files.write(f.toPath(), TEXTS[i].getBytes(StandardCharsets.UTF_8));
            }
            read();
            c.eq(free + 1, BannerPatterns.freeCount(), "a pack's free pattern joins the list");
            c.eq("vbst:waves", BannerPatterns.byIndex(free + 1).getHashname(), "after the game's own");
            c.eq(Arrays.asList("flo", "vbst:moon", "vbst:sun"), hashes(new ItemStack(ModItems.flowerBannerPattern)),
                    "the flower item has its own and the pack's, in the tag's order");
            c.eq(1, BannerPatterns.selectable(new ItemStack(ModItems.creeperBannerPattern)).length, "the creeper item keeps its one");
            c.eq(0, BannerPatterns.selectable(new ItemStack(Items.STICK)).length, "a stick has none");
            use(c);
        } finally {
            delete(pack);
            read();
        }
        c.eq(free, BannerPatterns.freeCount(), "without the pack, the free list is as before");
        c.eq(count, BannerPatterns.count(), "and so is the whole list");
    }

    private static void use(Check c) {
        WorldServer world = FMLCommonHandler.instance().getMinecraftServerInstance().getWorld(0);
        FakePlayer player = FakePlayerFactory.getMinecraft(world);
        ContainerLoom loom = new ContainerLoom(new InventoryPlayer(player), world, BlockPos.ORIGIN);
        c.eq(0, loom.selectable().length, "an empty loom offers nothing");
        loom.getSlot(0).putStack(new ItemStack(Items.BANNER, 1, 15));
        loom.getSlot(1).putStack(new ItemStack(Items.DYE, 1, 1));
        c.eq(BannerPatterns.freeCount(), loom.selectable().length, "a banner and a dye: the free patterns");
        c.ok(loom.enchantItem(player, (byte) BannerPatterns.freeCount()), "the pack's free pattern can be picked");
        c.eq("vbst:waves", made(loom), "and is made");
        loom.getSlot(2).putStack(new ItemStack(ModItems.flowerBannerPattern));
        c.eq("", made(loom), "an item with several designs waits for a pick");
        int[] three = loom.selectable();
        c.ok(!loom.enchantItem(player, 1), "a free pattern cannot be picked over the item's");
        c.ok(three.length == 3 && loom.enchantItem(player, three[2]), "the item's third design can be picked");
        c.eq("vbst:sun", made(loom), "and is made");
        loom.getSlot(2).putStack(new ItemStack(ModItems.creeperBannerPattern));
        c.eq("cre", made(loom), "an item with one design needs no pick");
        loom.getSlot(1).putStack(ItemStack.EMPTY);
        c.eq("", made(loom), "no dye, no banner");
    }

    /** @return the hash name of the pattern on the loom's result, or "" */
    private static String made(ContainerLoom loom) {
        ItemStack out = loom.getSlot(3).getStack();
        return out.isEmpty() || TileEntityBanner.getPatterns(out) == 0 ? ""
                : out.getSubCompound("BlockEntityTag").getTagList("Patterns", 10).getCompoundTagAt(0).getString("Pattern");
    }

    private static List<String> hashes(ItemStack item) {
        List<String> out = new ArrayList<String>();
        for (int i : BannerPatterns.selectable(item)) {
            out.add(BannerPatterns.byIndex(i).getHashname());
        }
        return out;
    }

    private static void read() {
        PackRepository.reload();
        DataPacks.scanDropIns();
        Tags.filesChanged();
        DataRegistries.load();
    }

    private static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) {
            for (File child : children) {
                delete(child);
            }
        }
        f.delete();
    }
}

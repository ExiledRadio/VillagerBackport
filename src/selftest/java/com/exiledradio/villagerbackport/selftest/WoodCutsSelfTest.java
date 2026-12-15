package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.ModConfig;
import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.block.CutterKind;
import com.exiledradio.villagerbackport.block.StonecutterRecipes;
import com.exiledradio.villagerbackport.block.WoodCuts;
import com.exiledradio.villagerbackport.block.WoodCuts.Part;
import com.exiledradio.villagerbackport.block.WoodCuts.Wood;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fml.common.Loader;

import java.io.File;
import java.io.PrintWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code -Pselftest=woodcuts}: the fletching table's wood list ({@link WoodCuts}). Counts every wood's cuts with the
 * list off (what the crafting recipes alone give) and on, writes both to {@code woodcuts-report.txt}, and checks the
 * counts of a few, that no cut gives more wood than it takes, the blocked-inputs setting, the switch, and JEI's list.
 */
public final class WoodCutsSelfTest implements SelfTest {

    /** The mod each newer wood comes with. */
    private static final Map<String, String> OWNER = new LinkedHashMap<String, String>();

    static {
        OWNER.put("crimson", "netherupdatebackport");
        OWNER.put("warped", "netherupdatebackport");
        OWNER.put("mangrove", "wildupdatebackport");
        OWNER.put("cherry", "trailsandtalesbackport");
        OWNER.put("bamboo", "trailsandtalesbackport");
        OWNER.put("pale_oak", "trickytrialsbackport");
        OWNER.put("poplar", "gamedropsbackport");
    }

    @Override
    public String name() {
        return "woodcuts";
    }

    @Override
    public void run(Check c) throws Exception {
        boolean was = ModConfig.workstations.fletchingWoodCuts;
        StringBuilder report = new StringBuilder();
        try {
            ModConfig.workstations.fletchingWoodCuts = false;
            StonecutterRecipes.invalidate();
            Map<String, int[]> before = census(report, "BEFORE (crafting recipes only)");

            ModConfig.workstations.fletchingWoodCuts = true;
            StonecutterRecipes.invalidate();
            Map<String, int[]> after = census(report, "AFTER");

            report.append("\nSUMMARY wood\tinputs before\tcuts before\tinputs after\tcuts after\n");
            for (String wood : after.keySet()) {
                int[] b = before.get(wood);
                int[] a = after.get(wood);
                report.append(wood).append('\t').append(b[0]).append('\t').append(b[1]).append('\t')
                        .append(a[0]).append('\t').append(a[1]).append('\n');
                VillagerBackport.LOGGER.info("WOODCUTS {} inputs {} -> {}, cuts {} -> {}", wood, b[0], a[0], b[1], a[1]);
                c.ok(a[1] >= b[1], wood + ": no cuts lost");
            }
            write(report);

            woods(c);
            counts(c);
            noGain(c);
            blocked(c);
            jei(c);
        } finally {
            ModConfig.workstations.fletchingWoodCuts = was;
            StonecutterRecipes.invalidate();
        }
        switchOff(c);
    }

    /** @return wood name to {inputs that cut, cuts}, each wood's lines added to the report */
    private static Map<String, int[]> census(StringBuilder report, String title) {
        report.append("== ").append(title).append('\n');
        Map<String, int[]> out = new LinkedHashMap<String, int[]>();
        StonecutterRecipes table = StonecutterRecipes.of(CutterKind.WOOD);
        for (Map.Entry<Wood, Map<Part, ItemStack>> entry : WoodCuts.resolved().entrySet()) {
            int inputs = 0;
            int cuts = 0;
            for (Map.Entry<Part, ItemStack> part : entry.getValue().entrySet()) {
                List<ItemStack> results = table.resultsFor(part.getValue());
                if (results.isEmpty()) {
                    continue;
                }
                inputs++;
                cuts += results.size();
                report.append(entry.getKey().name).append('\t').append(name(part.getValue())).append('\t');
                for (ItemStack result : results) {
                    report.append(' ').append(name(result)).append('*').append(result.getCount());
                }
                report.append('\n');
            }
            out.put(entry.getKey().name, new int[] {inputs, cuts});
        }
        return out;
    }

    private static String name(ItemStack stack) {
        return stack.getItem().getRegistryName() + (stack.getHasSubtypes() || stack.getMetadata() != 0 ? ":" + stack.getMetadata() : "");
    }

    private static void write(StringBuilder report) {
        try {
            File file = new File("woodcuts-report.txt");
            PrintWriter out = new PrintWriter(file, "UTF-8");
            out.print(report);
            out.close();
            VillagerBackport.LOGGER.info("WOODCUTS report written to {}", file.getAbsolutePath());
        } catch (Exception e) {
            VillagerBackport.LOGGER.warn("WOODCUTS report not written", e);
        }
    }

    private static Map<Part, ItemStack> parts(String wood) {
        for (Map.Entry<Wood, Map<Part, ItemStack>> entry : WoodCuts.resolved().entrySet()) {
            if (entry.getKey().name.equals(wood)) {
                return entry.getValue();
            }
        }
        return new LinkedHashMap<Part, ItemStack>();
    }

    /** Each wood whose mod is installed has its log and planks, and they cut. */
    private void woods(Check c) {
        StonecutterRecipes table = StonecutterRecipes.of(CutterKind.WOOD);
        for (Wood wood : WoodCuts.all()) {
            String owner = OWNER.get(wood.name);
            Map<Part, ItemStack> parts = parts(wood.name);
            if (owner != null && !Loader.isModLoaded(owner)) {
                c.ok(!parts.containsKey(Part.PLANKS), wood.name + ": no cuts without " + owner);
                continue;
            }
            c.ok(parts.containsKey(Part.LOG) && parts.containsKey(Part.PLANKS), wood.name + ": log and planks found");
            ItemStack log = parts.get(Part.LOG);
            c.ok(log != null && !table.resultsFor(log).isEmpty(), wood.name + ": its log cuts");
        }
    }

    private static int cut(ItemStack in, ItemStack out) {
        if (in == null || out == null) {
            return -1;
        }
        for (ItemStack result : StonecutterRecipes.of(CutterKind.WOOD).resultsFor(in)) {
            if (result.getItem() == out.getItem() && result.getMetadata() == out.getMetadata()) {
                return result.getCount();
            }
        }
        return 0;
    }

    private void counts(Check c) {
        Map<Part, ItemStack> oak = parts("oak");
        ItemStack log = oak.get(Part.LOG);
        c.eq(4, cut(log, oak.get(Part.PLANKS)), "oak log -> planks");
        c.eq(4, cut(log, oak.get(Part.STAIRS)), "oak log -> stairs");
        c.eq(8, cut(log, oak.get(Part.SLAB)), "oak log -> slabs");
        c.eq(4, cut(log, oak.get(Part.FENCE)), "oak log -> fences");
        c.eq(1, cut(log, oak.get(Part.FENCE_GATE)), "oak log -> fence gate");
        c.eq(2, cut(log, oak.get(Part.DOOR)), "oak log -> doors");
        c.eq(4, cut(log, oak.get(Part.TRAPDOOR)), "oak log -> trapdoors");
        c.eq(2, cut(log, oak.get(Part.SIGN)), "oak log -> signs");
        c.eq(2, cut(log, oak.get(Part.PRESSURE_PLATE)), "oak log -> pressure plates");
        c.eq(4, cut(log, oak.get(Part.BUTTON)), "oak log -> buttons");
        if (oak.containsKey(Part.WOOD)) {
            c.eq(1, cut(oak.get(Part.WOOD), log), "oak wood -> log");
        }
        c.eq(4, cut(oak.get(Part.STRIPPED_LOG), oak.get(Part.PLANKS)), "stripped oak log -> planks");
        c.eq(0, cut(oak.get(Part.PLANKS), oak.get(Part.DOOR)), "planks don't cut into doors");
        c.eq(2, cut(oak.get(Part.PLANKS), oak.get(Part.SLAB)), "planks -> slabs");
        c.eq(1, cut(oak.get(Part.STAIRS), oak.get(Part.PLANKS)), "stairs -> planks");
        c.eq(2, cut(oak.get(Part.DOOR), oak.get(Part.TRAPDOOR)), "door -> trapdoors");
        c.eq(2, cut(oak.get(Part.SIGN), oak.get(Part.PLANKS)), "sign -> planks");
        c.eq(0, cut(oak.get(Part.TRAPDOOR), oak.get(Part.PRESSURE_PLATE)),
                "trapdoor doesn't cut into a pressure plate (MasterCutter's wood-from-nothing loop)");

        // Spruce: Core's shared trapdoor and V&P's own sign.
        Map<Part, ItemStack> spruce = parts("spruce");
        c.eq(4, cut(spruce.get(Part.LOG), spruce.get(Part.TRAPDOOR)), "spruce log -> Core's spruce trapdoors");
        c.eq(2, cut(spruce.get(Part.LOG), spruce.get(Part.SIGN)), "spruce log -> V&P's spruce signs");
        Map<Part, ItemStack> darkOak = parts("dark_oak");
        c.eq(8, cut(darkOak.get(Part.LOG), darkOak.get(Part.SLAB)), "dark oak log (log2:1) -> slabs");

        if (Loader.isModLoaded("trickytrialsbackport")) {
            c.eq(1, cut(log, oak.get(Part.SHELF)), "oak log -> shelf");
            Map<Part, ItemStack> pale = parts("pale_oak");
            c.eq(2, cut(pale.get(Part.LOG), pale.get(Part.DOOR)), "pale oak log -> doors");
        }
        if (Loader.isModLoaded("trailsandtalesbackport")) {
            c.eq(1, cut(oak.get(Part.HANGING_SIGN), oak.get(Part.STRIPPED_LOG)), "oak hanging sign -> 1 stripped log");
            Map<Part, ItemStack> bamboo = parts("bamboo");
            ItemStack block = bamboo.get(Part.LOG);
            c.eq(2, cut(block, bamboo.get(Part.PLANKS)), "bamboo block -> planks");
            c.eq(1, cut(block, bamboo.get(Part.DOOR)), "bamboo block -> door");
            c.eq(2, cut(block, bamboo.get(Part.MOSAIC)), "bamboo block -> mosaic");
            c.eq(4, cut(block, bamboo.get(Part.MOSAIC_SLAB)), "bamboo block -> mosaic slabs");
            c.eq(1, cut(bamboo.get(Part.MOSAIC), bamboo.get(Part.PLANKS)), "mosaic -> planks");
            c.eq(1, cut(bamboo.get(Part.MOSAIC_STAIRS), bamboo.get(Part.TRAPDOOR)), "mosaic stairs -> trapdoor");
            c.eq(0, cut(bamboo.get(Part.PRESSURE_PLATE), bamboo.get(Part.SIGN)), "bamboo pressure plate doesn't cut into a sign");
            Map<Part, ItemStack> cherry = parts("cherry");
            c.eq(4, cut(cherry.get(Part.LOG), cherry.get(Part.PLANKS)), "cherry log -> planks");
        }
        if (Loader.isModLoaded("netherupdatebackport")) {
            Map<Part, ItemStack> crimson = parts("crimson");
            c.eq(8, cut(crimson.get(Part.WOOD), crimson.get(Part.SLAB)), "crimson hyphae -> slabs");
        }
        if (Loader.isModLoaded("wildupdatebackport")) {
            Map<Part, ItemStack> mangrove = parts("mangrove");
            c.eq(2, cut(mangrove.get(Part.STRIPPED_WOOD), mangrove.get(Part.SIGN)), "stripped mangrove wood -> signs");
        }
        if (Loader.isModLoaded("gamedropsbackport")) {
            Map<Part, ItemStack> poplar = parts("poplar");
            c.eq(4, cut(poplar.get(Part.LOG), poplar.get(Part.BUTTON)), "poplar log -> buttons");
        }
    }

    /** No cut of a wood's parts gives more planks' worth than it takes, so no chain of cuts makes wood. */
    private void noGain(Check c) {
        StonecutterRecipes table = StonecutterRecipes.of(CutterKind.WOOD);
        int checked = 0;
        int bad = 0;
        for (Map.Entry<Wood, Map<Part, ItemStack>> entry : WoodCuts.resolved().entrySet()) {
            int p = entry.getKey().planksPerLog;
            for (Map.Entry<Part, ItemStack> from : entry.getValue().entrySet()) {
                for (ItemStack result : table.resultsFor(from.getValue())) {
                    for (Map.Entry<Part, ItemStack> to : entry.getValue().entrySet()) {
                        if (to.getValue().getItem() == result.getItem() && to.getValue().getMetadata() == result.getMetadata()) {
                            checked++;
                            if (WoodCuts.value(to.getKey(), p) * result.getCount() > WoodCuts.value(from.getKey(), p)) {
                                bad++;
                                c.fail(entry.getKey().name + " " + from.getKey() + " -> " + to.getKey() + "*" + result.getCount()
                                        + " gives more wood than it takes");
                            }
                        }
                    }
                }
            }
        }
        c.ok(checked > 300 && bad == 0, "no cut gains wood (" + checked + " checked)");
    }

    private void blocked(Check c) {
        String[] was = ModConfig.workstations.blockedFletchingInputs;
        try {
            ModConfig.workstations.blockedFletchingInputs = new String[] {"minecraft:wooden_door", "minecraft:log"};
            StonecutterRecipes.invalidate();
            Map<Part, ItemStack> oak = parts("oak");
            c.ok(StonecutterRecipes.of(CutterKind.WOOD).resultsFor(oak.get(Part.DOOR)).isEmpty(), "a blocked door isn't taken");
            c.ok(StonecutterRecipes.of(CutterKind.WOOD).resultsFor(oak.get(Part.LOG)).isEmpty(), "a blocked oak log isn't taken");
            c.ok(!StonecutterRecipes.of(CutterKind.WOOD).resultsFor(oak.get(Part.PLANKS)).isEmpty(), "planks still are");
        } finally {
            ModConfig.workstations.blockedFletchingInputs = was;
            StonecutterRecipes.invalidate();
        }
    }

    private void jei(Check c) {
        Map<Part, ItemStack> oak = parts("oak");
        boolean found = false;
        for (ItemStack[] cut : StonecutterRecipes.of(CutterKind.WOOD).all()) {
            if (cut[0].getItem() == oak.get(Part.LOG).getItem() && cut[0].getMetadata() == 0
                    && cut[1].getItem() == oak.get(Part.DOOR).getItem() && cut[1].getCount() == 2) {
                found = true;
            }
        }
        c.ok(found, "JEI's list has oak log -> 2 doors");
    }

    private void switchOff(Check c) {
        boolean was = ModConfig.workstations.fletchingWoodCuts;
        try {
            ModConfig.workstations.fletchingWoodCuts = false;
            StonecutterRecipes.invalidate();
            Map<Part, ItemStack> oak = parts("oak");
            c.eq(0, cut(oak.get(Part.LOG), oak.get(Part.DOOR)), "with fletchingWoodCuts off, no log -> door");
            c.eq(4, cut(oak.get(Part.LOG), oak.get(Part.PLANKS)), "with it off, log -> planks still derived");
        } finally {
            ModConfig.workstations.fletchingWoodCuts = was;
            StonecutterRecipes.invalidate();
        }
    }
}

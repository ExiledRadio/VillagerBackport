package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;

import net.minecraft.entity.monster.EntityMob;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.EntityEntryBuilder;

import java.io.File;

/**
 * Test only, never shipped: stands in for the Nether Update Backport's zoglin ({@code netherupdatebackport:zoglin}) in
 * this mod's dev environment, which doesn't have that mod. Only when the file {@code fake-nu} exists in the run
 * directory and the real mod is not loaded.
 */
@Mod.EventBusSubscriber(modid = VillagerBackport.MOD_ID)
public final class FakeNetherUpdate {

    private FakeNetherUpdate() {
    }

    static boolean active() {
        return new File("fake-nu").exists() && !Loader.isModLoaded("netherupdatebackport");
    }

    /** A mob of no use but its name. */
    public static final class Zoglin extends EntityMob {
        public Zoglin(World world) {
            super(world);
        }
    }

    @SubscribeEvent
    public static void registerEntities(RegistryEvent.Register<EntityEntry> event) {
        if (!active()) {
            return;
        }
        event.getRegistry().register(EntityEntryBuilder.create().entity(Zoglin.class)
                .id(new ResourceLocation("netherupdatebackport", "zoglin"), 911).name("netherupdatebackport.zoglin")
                .tracker(80, 3, true).build());
        VillagerBackport.LOGGER.info("SELFTEST fake Nether Update zoglin registered");
    }
}

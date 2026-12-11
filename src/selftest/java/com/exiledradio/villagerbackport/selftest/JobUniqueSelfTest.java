package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.data.VillagerTradeData;
import com.exiledradio.villagerbackport.job.Employment;
import com.exiledradio.villagerbackport.job.JobSite;
import com.exiledradio.villagerbackport.job.PoiTickets;
import com.exiledradio.villagerbackport.job.WorkstationIndex;

import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One villager per workstation, as 1.14's job-site POIs allow (one ticket each).
 *
 * <p>Twelve unemployed villagers, a nitwit and a baby around four fletching tables on a stone platform
 * in the sky. The villagers are ticked by hand with the world clock moving. After every tick of every
 * phase, each workstation's holders are counted - loaded villagers and the saved copies of any that are
 * unloaded - and the most any one workstation ever had is reported per phase:
 * <ul>
 *   <li>{@code crowd}: everyone looks for work at once.</li>
 *   <li>{@code far}: an owner is moved 70 blocks off (asleep in a far bed, say) and not ticked.</li>
 *   <li>{@code unload}: an owner's chunk unloads (the entity leaves the world without dying), then loads.</li>
 *   <li>{@code reload}: every villager is saved and loaded again, and the claim registry with them.</li>
 *   <li>{@code legacy}: an old save where two villagers already hold the same workstation.</li>
 *   <li>{@code death}: an owner dies and its workstation goes to someone else.</li>
 * </ul>
 */
public final class JobUniqueSelfTest implements SelfTest {

    private static final int Y = 200;
    private static final BlockPos O = new BlockPos(21000, Y, 21000);

    private WorldServer world;
    private final List<EntityVillager> ticked = new ArrayList<EntityVillager>();
    /** Villagers out of the world (unloaded chunk), as their saved data. */
    private final List<NBTTagCompound> unloaded = new ArrayList<NBTTagCompound>();
    private final List<BlockPos> sites = new ArrayList<BlockPos>();
    private EntityVillager baby;
    private EntityVillager nitwit;

    @Override
    public String name() {
        return "jobunique";
    }

    @Override
    public void run(Check c) throws Exception {
        this.world = DimensionManager.getWorld(0);
        Block fletching = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("villagerbackport:fletching_table"));
        if (!c.ok(fletching != null && fletching != Blocks.AIR, "fletching table registered")) {
            return;
        }
        long time = this.world.getWorldTime();
        this.world.setWorldTime(time - time % 24000L + 3000L);

        for (int x = -32; x <= 112; x += 16) {
            for (int z = -32; z <= 48; z += 16) {
                this.world.getChunk(O.add(x, 0, z));
            }
        }
        fill(O.add(-20, -1, -20), O.add(100, -1, 30), Blocks.STONE.getDefaultState());
        fill(O.add(-20, 0, -20), O.add(100, 4, 30), Blocks.AIR.getDefaultState());

        for (int i = 0; i < 4; i++) {
            this.sites.add(put(O.add(i * 4 - 6, 0, 0), fletching));
        }
        WorkstationIndex.invalidateAll();

        for (int i = 0; i < 12; i++) {
            this.ticked.add(villager(O.add((i % 6) * 2 - 6, 0, 3 + (i / 6) * 2), false));
        }
        this.baby = villager(O.add(0, 0, -3), false);
        this.baby.setGrowingAge(-24000);
        this.ticked.add(this.baby);
        this.nitwit = villager(O.add(2, 0, -3), false);
        VillagerTradeData.root(this.nitwit).setBoolean("Nitwit", true);
        this.ticked.add(this.nitwit);

        // crowd
        int crowd = run("crowd", 1200);
        c.eq(0, Math.max(0, crowd - 1), "crowd: villagers over one on a workstation");
        c.eq(4, claimedSites(), "crowd: all four workstations taken");
        c.ok(JobSite.get(this.baby) == null, "crowd: the baby holds no workstation");
        c.ok(JobSite.get(this.nitwit) == null, "crowd: the nitwit holds no workstation");

        // far: an owner 70 blocks away and asleep (not ticked)
        EntityVillager far = ownerOf(this.sites.get(0));
        int farMax = 1;
        if (c.ok(far != null, "far: a workstation owner to send away")) {
            far.setPositionAndUpdate(far.posX + 70, far.posY, far.posZ);
            this.ticked.remove(far);
            farMax = run("far", 600);
            this.ticked.add(far);
            far.setPositionAndUpdate(far.posX - 70, far.posY, far.posZ);
            farMax = Math.max(farMax, run("far-back", 300));
        }
        c.eq(0, Math.max(0, farMax - 1), "far: villagers over one on a workstation while its owner was away");

        // unload: an owner's chunk unloads, then loads again
        EntityVillager gone = ownerOf(this.sites.get(1));
        int unloadMax = 1;
        if (c.ok(gone != null, "unload: a workstation owner to unload")) {
            NBTTagCompound saved = unload(gone);
            unloadMax = run("unload", 600);
            this.unloaded.remove(saved);
            this.ticked.add(load(saved));
            unloadMax = Math.max(unloadMax, run("unload-back", 300));
        }
        c.eq(0, Math.max(0, unloadMax - 1), "unload: villagers over one on a workstation across a chunk unload and load");

        // reload: every villager saved and loaded, and the registry with it
        Map<BlockPos, Integer> before = holders();
        Map<BlockPos, UUID> ticketsBefore = ours(PoiTickets.holdersForTest(PoiTickets.Kind.JOB, this.world));
        List<NBTTagCompound> all = new ArrayList<NBTTagCompound>();
        for (EntityVillager v : new ArrayList<EntityVillager>(this.ticked)) {
            all.add(unload(v));
        }
        this.unloaded.clear();
        reloadRegistry();
        for (NBTTagCompound tag : all) {
            EntityVillager v = load(tag);
            this.ticked.add(v);
            if (VillagerTradeData.root(v).getBoolean("Nitwit")) {
                this.nitwit = v;
            }
            if (v.isChild()) {
                this.baby = v;
            }
        }
        c.eq(before, holders(), "reload: the same claims after a save and load");
        c.eq(4, ticketsBefore.size(), "reload: the register held all four workstations before the save");
        c.eq(ticketsBefore, ours(PoiTickets.holdersForTest(PoiTickets.Kind.JOB, this.world)),
                "reload: the register holds the same tickets after a save and load");
        c.ok(ticketsMatchClaims(ticketsBefore), "reload: every ticket's holder is the villager carrying that claim");
        int reloadMax = run("reload", 600);
        c.eq(0, Math.max(0, reloadMax - 1), "reload: villagers over one on a workstation after a save and load");

        // legacy: two villagers already on the same workstation, the registry knowing nothing of it
        BlockPos shared = this.sites.get(2);
        EntityVillager keeper = ownerOf(shared);
        EntityVillager intruder = null;
        for (EntityVillager v : this.ticked) {
            if (v != keeper && v != this.baby && v != this.nitwit && JobSite.get(v) == null) {
                intruder = v;
                break;
            }
        }
        int legacyStart = 0;
        int legacyEnd = 0;
        EntityVillager loser = null;
        if (c.ok(keeper != null && intruder != null, "legacy: an owner and a villager without a workstation to share it")) {
            // Written straight into the villager's data, as an old save has it: the register would
            // refuse the claim otherwise. Neither has traded, so the loser would lose its job if a
            // shared old-save claim still cost it one.
            Employment.assign(intruder, "fletcher", false);
            NBTTagCompound root = VillagerTradeData.root(intruder);
            root.setInteger("JobSiteX", shared.getX());
            root.setInteger("JobSiteY", shared.getY());
            root.setInteger("JobSiteZ", shared.getZ());
            // A save from before the register: neither claim carries its dimension.
            root.removeTag("JobSiteDim");
            VillagerTradeData.root(keeper).removeTag("JobSiteDim");
            forgetRegistry();
            legacyStart = holders().get(shared);
            run("legacy", 300);
            Integer end = holders().get(shared);
            legacyEnd = end == null ? 0 : end;
            EntityVillager winner = ownerOf(shared);
            loser = winner == keeper ? intruder : keeper;
            VillagerBackport.LOGGER.info("SELFTEST jobunique legacy: kept by the {} (keeper {} blocks from it, intruder {})", winner == keeper ? "first holder" : "intruder",
                    String.format("%.1f", Math.sqrt(keeper.getDistanceSqToCenter(shared))), String.format("%.1f", Math.sqrt(intruder.getDistanceSqToCenter(shared))));
            c.ok(!Employment.isUnemployed(loser), "legacy: the villager that lost the old save's shared workstation keeps its job");
        }
        VillagerBackport.LOGGER.info("SELFTEST jobunique legacy: {} holders at the start, {} after 300 ticks", legacyStart, legacyEnd);
        c.eq(2, legacyStart, "legacy: the old save starts with two on one workstation");
        c.eq(1, legacyEnd, "legacy: an old save's shared workstation ends with one holder");
        int legacyMax = run("legacy-after", 300);
        c.eq(0, Math.max(0, legacyMax - 1), "legacy: no workstation shared afterwards");
        c.ok(loser != null && !Employment.isUnemployed(loser), "legacy: the loser still has its job afterwards");

        // death: the owner dies and someone else takes it
        BlockPos freed = this.sites.get(3);
        EntityVillager dying = ownerOf(freed);
        boolean retaken = false;
        if (c.ok(dying != null, "death: a workstation owner to die")) {
            dying.onDeath(DamageSource.GENERIC);
            dying.setDead();
            this.ticked.remove(dying);
            removeFromWorld(dying);
            int deathMax = run("death", 1200);
            c.eq(0, Math.max(0, deathMax - 1), "death: villagers over one on a workstation");
            retaken = ownerOf(freed) != null;
        }
        c.ok(retaken, "death: the dead villager's workstation was taken by another");

        for (EntityVillager v : this.ticked) {
            v.setDead();
            removeFromWorld(v);
        }
    }

    /** Ticks every ticked villager for that long, returning the most holders any workstation had. */
    private int run(String phase, int ticks) {
        int max = 0;
        int sharedTicks = 0;
        for (int t = 1; t <= ticks; t++) {
            this.world.getWorldInfo().setWorldTotalTime(this.world.getTotalWorldTime() + 1L);
            for (EntityVillager v : new ArrayList<EntityVillager>(this.ticked)) {
                if (!v.isDead) {
                    this.world.updateEntity(v);
                }
            }
            int most = 0;
            for (int n : holders().values()) {
                most = Math.max(most, n);
            }
            if (most > 1) {
                sharedTicks++;
            }
            max = Math.max(max, most);
        }
        VillagerBackport.LOGGER.info("SELFTEST jobunique {}: most villagers on one workstation {}, ticks with a shared workstation {}/{}, holders {}",
                phase, max, sharedTicks, ticks, holders());
        return max;
    }

    /** Holders per workstation, loaded villagers and unloaded saved ones together. */
    /** The register's tickets on this test's workstations: a village the world made nearby has its own. */
    private Map<BlockPos, UUID> ours(Map<BlockPos, UUID> tickets) {
        Map<BlockPos, UUID> out = new HashMap<BlockPos, UUID>();
        for (Map.Entry<BlockPos, UUID> e : tickets.entrySet()) {
            if (this.sites.contains(e.getKey())) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }

    private Map<BlockPos, Integer> holders() {
        Map<BlockPos, Integer> out = new HashMap<BlockPos, Integer>();
        List<EntityVillager> loaded = this.world.getEntitiesWithinAABB(EntityVillager.class,
                new AxisAlignedBB(O).grow(160, 20, 160));
        for (EntityVillager v : loaded) {
            if (!v.isDead) {
                add(out, JobSite.get(v));
            }
        }
        for (NBTTagCompound tag : this.unloaded) {
            NBTTagCompound root = tag.getCompoundTag("ForgeData").getCompoundTag("villagerbackport");
            if (root.hasKey("JobSiteX")) {
                add(out, new BlockPos(root.getInteger("JobSiteX"), root.getInteger("JobSiteY"), root.getInteger("JobSiteZ")));
            }
        }
        return out;
    }

    /** @return true if each ticket's holder is a ticked villager whose own claim is that block. */
    private boolean ticketsMatchClaims(Map<BlockPos, UUID> tickets) {
        for (Map.Entry<BlockPos, UUID> e : tickets.entrySet()) {
            EntityVillager owner = ownerOf(e.getKey());
            if (owner == null || !owner.getUniqueID().equals(e.getValue())) {
                return false;
            }
        }
        return true;
    }

    private static void add(Map<BlockPos, Integer> out, BlockPos pos) {
        if (pos != null) {
            Integer n = out.get(pos);
            out.put(pos, n == null ? 1 : n + 1);
        }
    }

    private int claimedSites() {
        int n = 0;
        Map<BlockPos, Integer> h = holders();
        for (BlockPos s : this.sites) {
            if (h.containsKey(s)) {
                n++;
            }
        }
        return n;
    }

    private EntityVillager ownerOf(BlockPos site) {
        for (EntityVillager v : this.ticked) {
            if (!v.isDead && site.equals(JobSite.get(v))) {
                return v;
            }
        }
        return null;
    }

    /** As a chunk unload does it: saved, and out of the world without dying. */
    private NBTTagCompound unload(EntityVillager v) {
        NBTTagCompound tag = new NBTTagCompound();
        v.writeToNBTOptional(tag);
        this.ticked.remove(v);
        removeFromWorld(v);
        this.unloaded.add(tag);
        return tag;
    }

    private void removeFromWorld(Entity v) {
        Chunk chunk = this.world.getChunk(v.chunkCoordX, v.chunkCoordZ);
        chunk.removeEntity(v);
        this.world.loadedEntityList.remove(v);
        this.world.onEntityRemoved(v);
    }

    /** As a chunk load does it. */
    private EntityVillager load(NBTTagCompound tag) {
        Entity e = EntityList.createEntityFromNBT(tag, this.world);
        this.world.getChunk(e.getPosition()).addEntity(e);
        this.world.loadEntities(Collections.singletonList(e));
        return (EntityVillager) e;
    }

    /** Saves the claim registry and reads it back into a fresh one, if there is a registry. */
    private void reloadRegistry() {
        call("reloadForTest");
    }

    /** Empties the claim registry without touching the villagers, as an old save has none. */
    private void forgetRegistry() {
        call("forgetForTest");
    }

    private void call(String method) {
        try {
            Class<?> k = Class.forName("com.exiledradio.villagerbackport.job.JobSiteTickets");
            k.getMethod(method, net.minecraft.world.World.class).invoke(null, this.world);
        } catch (ClassNotFoundException e) {
            VillagerBackport.LOGGER.info("SELFTEST jobunique: no claim registry, {} skipped", method);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private EntityVillager villager(BlockPos at, boolean unused) {
        EntityVillager villager = new EntityVillager(this.world, 0);
        villager.setLocationAndAngles(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, 0.0F, 0.0F);
        villager.enablePersistence();
        this.world.spawnEntity(villager);
        if (!Employment.isUnemployed(villager)) {
            Employment.unassign(villager);
        }
        return villager;
    }

    private BlockPos put(BlockPos pos, Block block) {
        IBlockState state = block.getDefaultState();
        if (state.getPropertyKeys().contains(BlockHorizontal.FACING)) {
            state = state.withProperty(BlockHorizontal.FACING, EnumFacing.SOUTH);
        }
        this.world.setBlockState(pos, state, 3);
        return pos;
    }

    private void fill(BlockPos a, BlockPos b, IBlockState state) {
        for (BlockPos pos : BlockPos.getAllInBoxMutable(a, b)) {
            this.world.setBlockState(pos, state, 2);
        }
    }
}

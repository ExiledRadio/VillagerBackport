package com.exiledradio.villagerbackport.selftest;

import com.exiledradio.villagerbackport.VillagerBackport;
import com.exiledradio.villagerbackport.data.VillagerTradeData;
import com.exiledradio.villagerbackport.job.Employment;
import com.exiledradio.villagerbackport.home.HomeSite;
import com.exiledradio.villagerbackport.job.PoiTickets;
import com.exiledradio.villagerbackport.job.WorkstationIndex;

import net.minecraft.block.BlockBed;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.init.Blocks;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.DimensionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * One villager per bed, as 1.14's home POIs allow (one ticket per bed, on its head).
 *
 * <p>Ten villagers around four beds on a stone platform in the sky, ticked by hand with the world clock
 * moving. After every tick, each bed's claimants are counted - loaded villagers and the saved copies of
 * unloaded ones - and the most any bed ever had is reported per phase:
 * <ul>
 *   <li>{@code night}: everyone looks for a bed and goes to sleep.</li>
 *   <li>{@code far}: an owner is moved 70 blocks off and not ticked.</li>
 *   <li>{@code unload}: an owner's chunk unloads (it leaves the world without dying), then loads.</li>
 *   <li>{@code reload}: every villager is saved and loaded again, and the claim registry with them.</li>
 *   <li>{@code legacy}: an old save where two villagers already hold the same bed.</li>
 *   <li>{@code death}: an owner dies and its bed goes to someone else.</li>
 *   <li>{@code night2}: a second night; every bed has at most one claimant and one sleeper.</li>
 * </ul>
 */
public final class BedUniqueSelfTest implements SelfTest {

    private static final int Y = 200;
    private static final BlockPos O = new BlockPos(23000, Y, 23000);

    private WorldServer world;
    private final List<EntityVillager> ticked = new ArrayList<EntityVillager>();
    /** Villagers out of the world (unloaded chunk), as their saved data. */
    private final List<NBTTagCompound> unloaded = new ArrayList<NBTTagCompound>();
    private final List<BlockPos> sites = new ArrayList<BlockPos>();

    @Override
    public String name() {
        return "bedunique";
    }

    @Override
    public void run(Check c) throws Exception {
        this.world = DimensionManager.getWorld(0);
        setTime(13500L);

        for (int x = -32; x <= 112; x += 16) {
            for (int z = -32; z <= 48; z += 16) {
                this.world.getChunk(O.add(x, 0, z));
            }
        }
        fill(O.add(-20, -1, -20), O.add(100, -1, 30), Blocks.STONE.getDefaultState());
        fill(O.add(-20, 0, -20), O.add(100, 4, 30), Blocks.AIR.getDefaultState());

        for (int i = 0; i < 4; i++) {
            this.sites.add(bed(O.add(i * 4 - 6, 0, 1)));
        }
        WorkstationIndex.invalidateAll();

        for (int i = 0; i < 10; i++) {
            this.ticked.add(villager(O.add((i % 5) * 2 - 5, 0, 4 + (i / 5) * 2)));
        }

        int night = run("night", 1200);
        c.eq(0, Math.max(0, night - 1), "night: villagers over one on a bed");
        c.eq(4, claimedSites(), "night: all four beds taken");
        VillagerBackport.LOGGER.info("SELFTEST bedunique night: {} asleep", sleepers());

        setTime(1000L);
        wakeAll();

        EntityVillager far = ownerOf(this.sites.get(0));
        int farMax = 1;
        if (c.ok(far != null, "far: a bed owner to send away")) {
            far.setPositionAndUpdate(far.posX + 70, far.posY, far.posZ);
            this.ticked.remove(far);
            farMax = run("far", 600);
            this.ticked.add(far);
            far.setPositionAndUpdate(far.posX - 70, far.posY, far.posZ);
            farMax = Math.max(farMax, run("far-back", 300));
        }
        c.eq(0, Math.max(0, farMax - 1), "far: villagers over one on a bed while its owner was away");

        EntityVillager gone = ownerOf(this.sites.get(1));
        int unloadMax = 1;
        if (c.ok(gone != null, "unload: a bed owner to unload")) {
            NBTTagCompound saved = unload(gone);
            unloadMax = run("unload", 600);
            this.unloaded.remove(saved);
            this.ticked.add(load(saved));
            unloadMax = Math.max(unloadMax, run("unload-back", 300));
        }
        c.eq(0, Math.max(0, unloadMax - 1), "unload: villagers over one on a bed across a chunk unload and load");

        Map<BlockPos, Integer> before = holders();
        Map<BlockPos, UUID> ticketsBefore = PoiTickets.holdersForTest(PoiTickets.Kind.HOME, this.world);
        List<NBTTagCompound> all = new ArrayList<NBTTagCompound>();
        for (EntityVillager v : new ArrayList<EntityVillager>(this.ticked)) {
            all.add(unload(v));
        }
        this.unloaded.clear();
        call("reloadForTest");
        for (NBTTagCompound tag : all) {
            this.ticked.add(load(tag));
        }
        c.eq(before, holders(), "reload: the same claims after a save and load");
        c.eq(4, ticketsBefore.size(), "reload: the register held all four beds before the save");
        c.eq(ticketsBefore, PoiTickets.holdersForTest(PoiTickets.Kind.HOME, this.world),
                "reload: the register holds the same tickets after a save and load");
        boolean match = true;
        for (Map.Entry<BlockPos, UUID> e : ticketsBefore.entrySet()) {
            EntityVillager owner = ownerOf(e.getKey());
            match &= owner != null && owner.getUniqueID().equals(e.getValue());
        }
        c.ok(match, "reload: every ticket's holder is the villager carrying that claim");
        int reloadMax = run("reload", 600);
        c.eq(0, Math.max(0, reloadMax - 1), "reload: villagers over one on a bed after a save and load");

        BlockPos shared = this.sites.get(2);
        EntityVillager keeper = ownerOf(shared);
        EntityVillager intruder = null;
        for (EntityVillager v : this.ticked) {
            if (v != keeper && HomeSite.get(v) == null) {
                intruder = v;
                break;
            }
        }
        int legacyStart = 0;
        int legacyEnd = 0;
        if (c.ok(keeper != null && intruder != null, "legacy: an owner and a villager without a bed to share it")) {
            NBTTagCompound root = VillagerTradeData.root(intruder);
            root.setInteger("HomeX", shared.getX());
            root.setInteger("HomeY", shared.getY());
            root.setInteger("HomeZ", shared.getZ());
            // A save from before the register: neither claim carries its dimension.
            root.removeTag("HomeDim");
            VillagerTradeData.root(keeper).removeTag("HomeDim");
            call("forgetForTest");
            legacyStart = holders().get(shared);
            run("legacy", 300);
            Integer end = holders().get(shared);
            legacyEnd = end == null ? 0 : end;
            EntityVillager winner = ownerOf(shared);
            VillagerBackport.LOGGER.info("SELFTEST bedunique legacy: kept by the {} (keeper {} blocks from it, intruder {})",
                    winner == keeper ? "first holder" : winner == intruder ? "intruder" : "nobody",
                    String.format("%.1f", Math.sqrt(keeper.getDistanceSqToCenter(shared))),
                    String.format("%.1f", Math.sqrt(intruder.getDistanceSqToCenter(shared))));
        }
        VillagerBackport.LOGGER.info("SELFTEST bedunique legacy: {} holders at the start, {} after 300 ticks", legacyStart, legacyEnd);
        c.eq(2, legacyStart, "legacy: the old save starts with two on one bed");
        c.eq(1, legacyEnd, "legacy: an old save's shared bed ends with one holder");
        int legacyMax = run("legacy-after", 300);
        c.eq(0, Math.max(0, legacyMax - 1), "legacy: no bed shared afterwards");

        BlockPos freed = this.sites.get(3);
        EntityVillager dying = ownerOf(freed);
        boolean retaken = false;
        if (c.ok(dying != null, "death: a bed owner to die")) {
            dying.onDeath(DamageSource.GENERIC);
            dying.setDead();
            this.ticked.remove(dying);
            removeFromWorld(dying);
            int deathMax = run("death", 1200);
            c.eq(0, Math.max(0, deathMax - 1), "death: villagers over one on a bed");
            retaken = ownerOf(freed) != null;
        }
        c.ok(retaken, "death: the dead villager's bed was taken by another");

        setTime(13500L);
        int night2 = run("night2", 1200);
        c.eq(0, Math.max(0, night2 - 1), "night2: villagers over one on a bed");
        int asleep = sleepers();
        VillagerBackport.LOGGER.info("SELFTEST bedunique night2: {} asleep in {} beds", asleep, this.sites.size());
        c.ok(asleep <= this.sites.size(), "night2: no more sleepers than beds");

        for (EntityVillager v : this.ticked) {
            v.setDead();
            removeFromWorld(v);
        }
    }

    private void setTime(long timeOfDay) {
        long time = this.world.getWorldTime();
        this.world.setWorldTime(time - time % 24000L + 24000L + timeOfDay);
    }

    private void wakeAll() {
        for (EntityVillager v : this.ticked) {
            if (HomeSite.isSleeping(v)) {
                HomeSite.setSleeping(v, false);
                v.setNoGravity(false);
            }
        }
    }

    private int sleepers() {
        int n = 0;
        for (EntityVillager v : this.ticked) {
            if (!v.isDead && HomeSite.isSleeping(v)) {
                n++;
            }
        }
        return n;
    }

    private BlockPos bed(BlockPos foot) {
        IBlockState state = Blocks.BED.getDefaultState().withProperty(BlockBed.FACING, EnumFacing.NORTH);
        BlockPos head = foot.north();
        this.world.setBlockState(foot, state.withProperty(BlockBed.PART, BlockBed.EnumPartType.FOOT), 3);
        this.world.setBlockState(head, state.withProperty(BlockBed.PART, BlockBed.EnumPartType.HEAD), 3);
        return head;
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
        VillagerBackport.LOGGER.info("SELFTEST bedunique {}: most villagers on one bed {}, ticks with a shared bed {}/{}, holders {}",
                phase, max, sharedTicks, ticks, holders());
        return max;
    }

    /** Holders per workstation, loaded villagers and unloaded saved ones together. */
    private Map<BlockPos, Integer> holders() {
        Map<BlockPos, Integer> out = new HashMap<BlockPos, Integer>();
        List<EntityVillager> loaded = this.world.getEntitiesWithinAABB(EntityVillager.class,
                new AxisAlignedBB(O).grow(160, 20, 160));
        for (EntityVillager v : loaded) {
            if (!v.isDead) {
                add(out, HomeSite.get(v));
            }
        }
        for (NBTTagCompound tag : this.unloaded) {
            NBTTagCompound root = tag.getCompoundTag("ForgeData").getCompoundTag("villagerbackport");
            if (root.hasKey("HomeX")) {
                add(out, new BlockPos(root.getInteger("HomeX"), root.getInteger("HomeY"), root.getInteger("HomeZ")));
            }
        }
        return out;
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
            if (!v.isDead && site.equals(HomeSite.get(v))) {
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



    private void call(String method) {
        try {
            Class<?> k = Class.forName("com.exiledradio.villagerbackport.job.PoiTickets");
            k.getMethod(method, net.minecraft.world.World.class).invoke(null, this.world);
        } catch (ClassNotFoundException e) {
            VillagerBackport.LOGGER.info("SELFTEST bedunique: no claim registry, {} skipped", method);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private EntityVillager villager(BlockPos at) {
        EntityVillager villager = new EntityVillager(this.world, 0);
        villager.setLocationAndAngles(at.getX() + 0.5D, at.getY(), at.getZ() + 0.5D, 0.0F, 0.0F);
        villager.enablePersistence();
        this.world.spawnEntity(villager);
        if (!Employment.isUnemployed(villager)) {
            Employment.unassign(villager);
        }
        return villager;
    }

    private void fill(BlockPos a, BlockPos b, IBlockState state) {
        for (BlockPos pos : BlockPos.getAllInBoxMutable(a, b)) {
            this.world.setBlockState(pos, state, 2);
        }
    }
}

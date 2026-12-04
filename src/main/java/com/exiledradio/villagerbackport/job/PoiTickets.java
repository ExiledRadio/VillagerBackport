package com.exiledradio.villagerbackport.job;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IWorldEventListener;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraft.block.state.IBlockState;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.function.Function;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Who holds each workstation and each bed: 1.14's point-of-interest tickets, one per block.
 *
 * <h2>Why claims stopped being only on the villager</h2>
 * Claims used to live on the villagers alone, and a block counted as taken if a villager <em>near the
 * one searching</em> had recorded it. That only sees owners that are loaded and close: one asleep in a
 * bed across the village, wandered off past the search radius, or standing in a chunk that has not
 * loaded yet was invisible, its workstation or bed looked free, and a second villager took it. Nothing
 * ever noticed afterwards, so the two then shared it for good - for a bed, whoever got there first
 * slept and the other stood beside it, gave it up, and went looking for one at bedtime.
 *
 * <p>So each dimension keeps the 1.14 rule in one place: a job site (any workstation) and a home (a
 * bed, keyed on its head) each have at most one holder, by UUID, saved with the world. A villager may
 * only claim a block nobody holds, and a villager carrying a claim the register gives to someone else
 * loses it - which is how old saves that already have two villagers on one block sort themselves out:
 * the villager nearest it keeps it.
 *
 * <p>The villager still records its own claim as before; this only decides who is allowed one.
 */
public final class PoiTickets extends WorldSavedData {

    /** The kinds of point of interest that take one villager each. */
    public enum Kind {
        /** A workstation: 1.14's job site. */
        JOB("Tickets"),
        /** A bed, by its head: 1.14's home. */
        HOME("Homes");

        final String tag;

        Kind(String tag) {
            this.tag = tag;
        }
    }

    /** The file name kept from when this held job sites only, so a world that has one keeps it. */
    private static final String NAME = "villagerbackport_jobsites";

    /**
     * How long a holder can go unseen, while somebody wants its block, before the block is freed.
     *
     * <p>A holder that is merely in an unloaded chunk keeps its block - that is the point of the
     * register - but one removed by something that never told anyone (a mod deleting entities, an
     * edited save) would otherwise hold it forever. A full game day of being asked about it and never
     * once being loaded is long past anything a living villager does.
     */
    private static final long MISSING_TICKS = 24000L;

    private final Map<Kind, Map<BlockPos, UUID>> holders = new EnumMap<Kind, Map<BlockPos, UUID>>(Kind.class);

    /** When each absent holder was first found missing. Not saved: a restart starts the clock again. */
    private final Map<Kind, Map<BlockPos, Long>> missingSince = new EnumMap<Kind, Map<BlockPos, Long>>(Kind.class);

    public PoiTickets(String name) {
        super(name);
        for (Kind kind : Kind.values()) {
            this.holders.put(kind, new HashMap<BlockPos, UUID>());
            this.missingSince.put(kind, new HashMap<BlockPos, Long>());
        }
    }

    public PoiTickets() {
        this(NAME);
    }

    @Nullable
    private static PoiTickets of(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        MapStorage storage = world.getPerWorldStorage();
        PoiTickets data = (PoiTickets) storage.getOrLoadData(PoiTickets.class, NAME);
        if (data == null) {
            data = new PoiTickets();
            storage.setData(NAME, data);
        }
        return data;
    }

    /** @return who holds this block, or null if nobody does. */
    @Nullable
    public static UUID holder(Kind kind, World world, BlockPos pos) {
        PoiTickets data = of(world);
        return data == null ? null : data.holders.get(kind).get(pos);
    }

    /**
     * @return true if this villager may hold the block: nobody does, it already does, or the holder on
     * record is gone.
     */
    public static boolean isFreeFor(Kind kind, World world, BlockPos pos, EntityVillager villager) {
        PoiTickets data = of(world);
        if (data == null) {
            return true;
        }
        UUID holder = data.holders.get(kind).get(pos);
        if (holder == null || holder.equals(villager.getUniqueID())) {
            return true;
        }
        if (data.isStale(kind, world, pos, holder)) {
            data.holders.get(kind).remove(pos);
            data.missingSince.get(kind).remove(pos);
            data.markDirty();
            return true;
        }
        return false;
    }

    /** Takes the block for this villager if it may; @return true if it now holds it. */
    public static boolean take(Kind kind, World world, BlockPos pos, EntityVillager villager) {
        PoiTickets data = of(world);
        if (data == null) {
            return true;
        }
        if (!isFreeFor(kind, world, pos, villager)) {
            return false;
        }
        BlockPos key = pos.toImmutable();
        if (!villager.getUniqueID().equals(data.holders.get(kind).get(key))) {
            data.holders.get(kind).put(key, villager.getUniqueID());
            data.markDirty();
        }
        data.missingSince.get(kind).remove(key);
        return true;
    }

    /**
     * Takes the block for this villager, settling a claim made before the register existed.
     *
     * <p>A claim the register has never heard of comes from a save made before it existed. If more than
     * one loaded villager carries it, the one nearest the block is given it, not whichever happened to
     * be asked first.
     *
     * @param claimOf reads the claim of this kind a villager carries
     * @param radius how far around the block to look for other villagers carrying it
     * @return true if this villager holds the block
     */
    public static boolean settle(Kind kind, World world, BlockPos pos, EntityVillager villager,
                                 Function<EntityVillager, BlockPos> claimOf, double radius) {
        if (holder(kind, world, pos) == null) {
            EntityVillager best = villager;
            double bestDist = villager.getDistanceSqToCenter(pos);
            AxisAlignedBB box = new AxisAlignedBB(pos).grow(radius);
            for (EntityVillager other : world.getEntitiesWithinAABB(EntityVillager.class, box)) {
                if (other == villager || other.isDead || !pos.equals(claimOf.apply(other))) {
                    continue;
                }
                double d = other.getDistanceSqToCenter(pos);
                if (d < bestDist) {
                    best = other;
                    bestDist = d;
                }
            }
            if (best != villager) {
                take(kind, world, pos, best);
            }
        }
        return take(kind, world, pos, villager);
    }

    /** Gives the block up, if this villager is the one holding it. */
    public static void release(Kind kind, World world, BlockPos pos, EntityVillager villager) {
        PoiTickets data = of(world);
        if (data != null && villager.getUniqueID().equals(data.holders.get(kind).get(pos))) {
            data.holders.get(kind).remove(pos);
            data.missingSince.get(kind).remove(pos);
            data.markDirty();
        }
    }

    /** The block itself is gone. */
    public static void releaseBlock(Kind kind, World world, BlockPos pos) {
        PoiTickets data = of(world);
        if (data != null && data.holders.get(kind).remove(pos) != null) {
            data.missingSince.get(kind).remove(pos);
            data.markDirty();
        }
    }

    /** Everything this villager holds, of every kind, for a villager leaving for good. */
    static void releaseAll(World world, UUID owner) {
        PoiTickets data = of(world);
        if (data == null) {
            return;
        }
        boolean changed = false;
        for (Kind kind : Kind.values()) {
            for (Iterator<Map.Entry<BlockPos, UUID>> it = data.holders.get(kind).entrySet().iterator(); it.hasNext(); ) {
                Map.Entry<BlockPos, UUID> e = it.next();
                if (e.getValue().equals(owner)) {
                    data.missingSince.get(kind).remove(e.getKey());
                    it.remove();
                    changed = true;
                }
            }
        }
        if (changed) {
            data.markDirty();
        }
    }

    @Nullable
    private static BlockPos claimOf(Kind kind, EntityVillager villager) {
        return kind == Kind.JOB ? JobSite.get(villager)
                : com.exiledradio.villagerbackport.home.HomeSite.get(villager);
    }

    /**
     * @return true if the holder on record no longer stands behind the ticket: loaded but dead, loaded
     * but claiming something else, or missing for a day while the block was wanted.
     */
    private boolean isStale(Kind kind, World world, BlockPos pos, UUID holder) {
        Map<BlockPos, Long> missing = this.missingSince.get(kind);
        Entity entity = world instanceof WorldServer ? ((WorldServer) world).getEntityFromUuid(holder) : null;
        if (entity != null) {
            missing.remove(pos);
            if (!(entity instanceof EntityVillager) || entity.isDead) {
                return true;
            }
            return !pos.equals(claimOf(kind, (EntityVillager) entity));
        }
        long now = world.getTotalWorldTime();
        Long since = missing.get(pos);
        if (since == null || since > now) {
            missing.put(pos.toImmutable(), now);
            return false;
        }
        return now - since > MISSING_TICKS;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        for (Kind kind : Kind.values()) {
            Map<BlockPos, UUID> map = this.holders.get(kind);
            map.clear();
            NBTTagList list = nbt.getTagList(kind.tag, 10);
            for (int i = 0; i < list.tagCount(); i++) {
                NBTTagCompound t = list.getCompoundTagAt(i);
                map.put(new BlockPos(t.getInteger("X"), t.getInteger("Y"), t.getInteger("Z")),
                        new UUID(t.getLong("M"), t.getLong("L")));
            }
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        for (Kind kind : Kind.values()) {
            nbt.setTag(kind.tag, write(this.holders.get(kind)));
        }
        return nbt;
    }

    private static NBTTagList write(Map<BlockPos, UUID> map) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<BlockPos, UUID> e : map.entrySet()) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("X", e.getKey().getX());
            t.setInteger("Y", e.getKey().getY());
            t.setInteger("Z", e.getKey().getZ());
            t.setLong("M", e.getValue().getMostSignificantBits());
            t.setLong("L", e.getValue().getLeastSignificantBits());
            list.appendTag(t);
        }
        return list;
    }

    // ---- self-test hooks ------------------------------------------------------------------------

    /** Writes the register out and reads it back into a fresh one, as a save and load does. */
    public static void reloadForTest(World world) {
        PoiTickets old = of(world);
        if (old == null) {
            return;
        }
        PoiTickets fresh = new PoiTickets();
        fresh.readFromNBT(old.writeToNBT(new NBTTagCompound()));
        world.getPerWorldStorage().setData(NAME, fresh);
    }

    /** Empties the register, as a save from before it existed has none. */
    public static void forgetForTest(World world) {
        PoiTickets data = of(world);
        if (data != null) {
            for (Kind kind : Kind.values()) {
                data.holders.get(kind).clear();
                data.missingSince.get(kind).clear();
            }
            data.markDirty();
        }
    }

    // ---- villagers arriving and leaving ---------------------------------------------------------

    /** Watches villagers enter and leave each server world. */
    public static final class Events {

        @SubscribeEvent
        public void onWorldLoad(WorldEvent.Load event) {
            if (!event.getWorld().isRemote) {
                event.getWorld().addEventListener(new Listener(event.getWorld()));
            }
        }
    }

    /**
     * A villager removed dead - killed, turned into a zombie villager, gone to another
     * dimension - gives up its workstation and its bed. Unloading with its chunk is not leaving: it keeps it.
     */
    private static final class Listener implements IWorldEventListener {

        private final World world;

        Listener(World world) {
            this.world = world;
        }

        @Override
        public void onEntityAdded(Entity entity) {
        }

        @Override
        public void onEntityRemoved(Entity entity) {
            if (entity instanceof EntityVillager && entity.isDead) {
                releaseAll(this.world, entity.getUniqueID());
            }
        }

        @Override
        public void notifyBlockUpdate(World worldIn, BlockPos pos, IBlockState oldState, IBlockState newState, int flags) {
        }

        @Override
        public void notifyLightSet(BlockPos pos) {
        }

        @Override
        public void markBlockRangeForRenderUpdate(int x1, int y1, int z1, int x2, int y2, int z2) {
        }

        @Override
        public void playSoundToAllNearExcept(@Nullable EntityPlayer player, SoundEvent soundIn, SoundCategory category,
                                             double x, double y, double z, float volume, float pitch) {
        }

        @Override
        public void playRecord(SoundEvent soundIn, BlockPos pos) {
        }

        @Override
        public void spawnParticle(int particleID, boolean ignoreRange, double xCoord, double yCoord, double zCoord,
                                  double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        }

        @Override
        public void spawnParticle(int id, boolean ignoreRange, boolean minimiseParticleLevel, double x, double y,
                                  double z, double xSpeed, double ySpeed, double zSpeed, int... parameters) {
        }

        @Override
        public void broadcastSound(int soundID, BlockPos pos, int data) {
        }

        @Override
        public void playEvent(EntityPlayer player, int type, BlockPos blockPosIn, int data) {
        }

        @Override
        public void sendBlockBreakProgress(int breakerId, BlockPos pos, int progress) {
        }
    }
}

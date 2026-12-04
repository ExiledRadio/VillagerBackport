package com.exiledradio.villagerbackport.job;

import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.EntityVillager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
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
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Who holds each workstation: 1.14's job-site tickets, one per block.
 *
 * <h2>Why claims stopped being only on the villager</h2>
 * Claims used to live on the villagers alone, and a block counted as taken if a villager <em>near the
 * one searching</em> had recorded it. That only sees owners that are loaded and close: one asleep in a
 * bed across the village, wandered off past the search radius, or standing in a chunk that has not
 * loaded yet was invisible, its workstation looked free, and a second villager took it. Nothing ever
 * noticed afterwards, so the two then shared it for good.
 *
 * <p>So each dimension keeps the 1.14 rule in one place: a workstation has at most one holder, by
 * UUID, saved with the world. A villager may only claim a block nobody holds, and a villager carrying a
 * claim the register gives to someone else loses it - which is how old saves that already have two
 * villagers on one block sort themselves out: whoever is seen with it first keeps it.
 *
 * <p>The villager still records its own claim as before; this only decides who is allowed one.
 */
public final class JobSiteTickets extends WorldSavedData {

    private static final String NAME = "villagerbackport_jobsites";

    /**
     * How long a holder can go unseen, while somebody wants its workstation, before the block is freed.
     *
     * <p>A holder that is merely in an unloaded chunk keeps its workstation - that is the point of the
     * register - but one removed by something that never told anyone (a mod deleting entities, an
     * edited save) would otherwise hold the block forever. A full game day of being asked about it and
     * never once being loaded is long past anything a living villager does.
     */
    private static final long MISSING_TICKS = 24000L;

    private final Map<BlockPos, UUID> holders = new HashMap<BlockPos, UUID>();

    /** When each absent holder was first found missing. Not saved: a restart starts the clock again. */
    private final Map<BlockPos, Long> missingSince = new HashMap<BlockPos, Long>();

    public JobSiteTickets(String name) {
        super(name);
    }

    public JobSiteTickets() {
        this(NAME);
    }

    @Nullable
    private static JobSiteTickets of(World world) {
        if (world == null || world.isRemote) {
            return null;
        }
        MapStorage storage = world.getPerWorldStorage();
        JobSiteTickets data = (JobSiteTickets) storage.getOrLoadData(JobSiteTickets.class, NAME);
        if (data == null) {
            data = new JobSiteTickets();
            storage.setData(NAME, data);
        }
        return data;
    }

    /** @return who holds this workstation, or null if nobody does. */
    @Nullable
    public static UUID holder(World world, BlockPos pos) {
        JobSiteTickets data = of(world);
        return data == null ? null : data.holders.get(pos);
    }

    /**
     * @return true if this villager may hold the workstation: nobody does, it already does, or the
     * holder on record is gone.
     */
    public static boolean isFreeFor(World world, BlockPos pos, EntityVillager villager) {
        JobSiteTickets data = of(world);
        if (data == null) {
            return true;
        }
        UUID holder = data.holders.get(pos);
        if (holder == null || holder.equals(villager.getUniqueID())) {
            return true;
        }
        if (data.isStale(world, pos, holder)) {
            data.holders.remove(pos);
            data.missingSince.remove(pos);
            data.markDirty();
            return true;
        }
        return false;
    }

    /** Takes the workstation for this villager if it may; @return true if it now holds it. */
    public static boolean take(World world, BlockPos pos, EntityVillager villager) {
        JobSiteTickets data = of(world);
        if (data == null) {
            return true;
        }
        if (!isFreeFor(world, pos, villager)) {
            return false;
        }
        BlockPos key = pos.toImmutable();
        if (!villager.getUniqueID().equals(data.holders.get(key))) {
            data.holders.put(key, villager.getUniqueID());
            data.markDirty();
        }
        data.missingSince.remove(key);
        return true;
    }

    /** Gives the workstation up, if this villager is the one holding it. */
    public static void release(World world, BlockPos pos, EntityVillager villager) {
        JobSiteTickets data = of(world);
        if (data != null && villager.getUniqueID().equals(data.holders.get(pos))) {
            data.holders.remove(pos);
            data.missingSince.remove(pos);
            data.markDirty();
        }
    }

    /** The workstation itself is gone. */
    public static void releaseBlock(World world, BlockPos pos) {
        JobSiteTickets data = of(world);
        if (data != null && data.holders.remove(pos) != null) {
            data.missingSince.remove(pos);
            data.markDirty();
        }
    }

    /** Everything this villager holds, for a villager leaving for good. */
    static void releaseAll(World world, UUID owner) {
        JobSiteTickets data = of(world);
        if (data == null) {
            return;
        }
        boolean changed = false;
        for (Iterator<Map.Entry<BlockPos, UUID>> it = data.holders.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BlockPos, UUID> e = it.next();
            if (e.getValue().equals(owner)) {
                data.missingSince.remove(e.getKey());
                it.remove();
                changed = true;
            }
        }
        if (changed) {
            data.markDirty();
        }
    }

    /**
     * @return true if the holder on record no longer stands behind the ticket: loaded but dead, loaded
     * but claiming something else, or missing for a day while the block was wanted.
     */
    private boolean isStale(World world, BlockPos pos, UUID holder) {
        Entity entity = world instanceof WorldServer ? ((WorldServer) world).getEntityFromUuid(holder) : null;
        if (entity != null) {
            this.missingSince.remove(pos);
            if (!(entity instanceof EntityVillager) || entity.isDead) {
                return true;
            }
            return !pos.equals(JobSite.get((EntityVillager) entity));
        }
        long now = world.getTotalWorldTime();
        Long since = this.missingSince.get(pos);
        if (since == null || since > now) {
            this.missingSince.put(pos.toImmutable(), now);
            return false;
        }
        return now - since > MISSING_TICKS;
    }

    @Override
    public void readFromNBT(NBTTagCompound nbt) {
        this.holders.clear();
        NBTTagList list = nbt.getTagList("Tickets", 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound t = list.getCompoundTagAt(i);
            this.holders.put(new BlockPos(t.getInteger("X"), t.getInteger("Y"), t.getInteger("Z")),
                    new UUID(t.getLong("M"), t.getLong("L")));
        }
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        NBTTagList list = new NBTTagList();
        for (Map.Entry<BlockPos, UUID> e : this.holders.entrySet()) {
            NBTTagCompound t = new NBTTagCompound();
            t.setInteger("X", e.getKey().getX());
            t.setInteger("Y", e.getKey().getY());
            t.setInteger("Z", e.getKey().getZ());
            t.setLong("M", e.getValue().getMostSignificantBits());
            t.setLong("L", e.getValue().getLeastSignificantBits());
            list.appendTag(t);
        }
        nbt.setTag("Tickets", list);
        return nbt;
    }

    // ---- self-test hooks ------------------------------------------------------------------------

    /** Writes the register out and reads it back into a fresh one, as a save and load does. */
    public static void reloadForTest(World world) {
        JobSiteTickets old = of(world);
        if (old == null) {
            return;
        }
        JobSiteTickets fresh = new JobSiteTickets();
        fresh.readFromNBT(old.writeToNBT(new NBTTagCompound()));
        world.getPerWorldStorage().setData(NAME, fresh);
    }

    /** Empties the register, as a save from before it existed has none. */
    public static void forgetForTest(World world) {
        JobSiteTickets data = of(world);
        if (data != null) {
            data.holders.clear();
            data.missingSince.clear();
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
     * dimension - gives its workstation up. Unloading with its chunk is not leaving: it keeps it.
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

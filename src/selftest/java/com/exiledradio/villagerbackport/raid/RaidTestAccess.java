package com.exiledradio.villagerbackport.raid;

import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.ai.EntityAIBase;
import net.minecraft.entity.ai.EntityAITasks;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.monster.EntityWitch;

import javax.annotation.Nullable;

/**
 * Self-test only (compiled in with {@code -Pselftest}): the raid's package-private pieces, for
 * {@code com.exiledradio.villagerbackport.selftest.Raids114SelfTest}.
 */
public final class RaidTestAccess {

    private RaidTestAccess() {
    }

    public static void join(VillageRaid raid, int wave, EntityLiving raider) {
        raid.joinRaid(wave, raider, true);
    }

    public static void makeLeader(VillageRaid raid, int wave, EntityLiving raider) {
        raid.takeBanner(wave, raider);
    }

    @Nullable
    public static EntityLiving leaderOf(VillageRaid raid, int wave) {
        return raid.leaderOf(wave);
    }

    public static boolean canLead(EntityLiving raider) {
        return VillageRaid.canLead(raider);
    }

    public static void stop(VillageRaid raid) {
        raid.stop();
    }

    public static boolean isLeaderFlag(EntityLiving raider) {
        return RaiderData.isLeader(raider);
    }

    /** @return whether the raider's banner goal would set off now */
    public static boolean wantsBanner(EntityLiving raider) {
        for (EntityAITasks.EntityAITaskEntry entry : raider.tasks.taskEntries) {
            if (entry.action instanceof RaiderGoals.ObtainBanner) {
                return entry.action.shouldExecute();
            }
        }
        return false;
    }

    public static void pickUp(EntityLiving raider, EntityItem item) {
        RaiderGoals.pickUp(raider, item);
    }

    @Nullable
    public static EntityAIBase healGoal(EntityWitch witch) {
        for (EntityAITasks.EntityAITaskEntry entry : witch.targetTasks.taskEntries) {
            if (entry.action instanceof RaiderGoals.HealRaiders) {
                return entry.action;
            }
        }
        return null;
    }

    @Nullable
    public static EntityAIBase heldPlayerTarget(EntityWitch witch) {
        for (EntityAITasks.EntityAITaskEntry entry : witch.targetTasks.taskEntries) {
            if (entry.action instanceof RaiderGoals.UnlessHealing) {
                return entry.action;
            }
        }
        return null;
    }

    /** Starts the heal's 200-tick cooldown, as picking a raider does. */
    public static void startHealCooldown(EntityWitch witch) {
        EntityAIBase heal = healGoal(witch);
        if (heal != null) {
            heal.startExecuting();
        }
    }

    public static boolean healCoolingDown(EntityWitch witch) {
        EntityAIBase heal = healGoal(witch);
        return heal instanceof RaiderGoals.HealRaiders && ((RaiderGoals.HealRaiders) heal).coolingDown();
    }
}

package com.illusionary;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A floating puppet. A real mob: it has health, can be hit and can die. Aura steers it. */
public class PuppetEntity extends PathfinderMob {
    public static final int ATTACK_TICKS = 12;
    private static final byte ATTACK_EVENT = 4;

    UUID owner;
    Vec3 offset; // custom position relative to the owner's facing; null = use formation
    int attackDelay;
    private int attackTicks;

    public PuppetEntity(EntityType<? extends PuppetEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true; // drifts through blocks
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20);
    }

    void playAttack() {
        level().broadcastEntityEvent(this, ATTACK_EVENT);
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == ATTACK_EVENT) attackTicks = ATTACK_TICKS;
        else super.handleEntityEvent(id);
    }

    @Override
    public void tick() {
        super.tick();
        if (attackTicks > 0) attackTicks--;
    }

    /** 0 when idle, otherwise how far through the attack animation we are. */
    public float attackProgress(float partialTick) {
        return attackTicks == 0 ? 0 : Math.min(1, (ATTACK_TICKS - attackTicks + partialTick) / ATTACK_TICKS);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // the owner's own attacks pass through
        if (source.getEntity() != null && source.getEntity().getUUID().equals(owner)) return false;
        return super.hurtServer(level, source, amount);
    }

    @Override
    public boolean isPushable() { return false; }
}

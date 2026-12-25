package com.illusionary;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Everything belonging to one transformed player. */
public class Aura {
    static final DustParticleOptions BLUE = new DustParticleOptions(0x1E6BFF, 1.2f);
    static final DustParticleOptions WHITE = new DustParticleOptions(0xEAF6FF, 1.0f);

    public enum Behavior { FOLLOW, ATTACK, DEFEND }
    public enum Formation { CIRCLE, LINE, WINGS }
    public enum Targeting { NEAREST, LOOKED_AT, THREATS }

    private static final class Shard {
        Vec3 pos, velocity;
        int life = 40;
        final Props.Model model = new Props.Model();
        Shard(Vec3 pos, Vec3 velocity) { this.pos = pos; this.velocity = velocity; }
    }

    private static final class Copy {
        Vec3 pos;
        float yaw;
        final Props.Model model = new Props.Model();
        Copy(Vec3 pos, float yaw) { this.pos = pos; this.yaw = yaw; }
    }

    // player choices (kept while the server runs)
    public Behavior behavior = Behavior.FOLLOW;
    public Formation formation = Formation.CIRCLE;
    public Targeting targeting = Targeting.NEAREST;
    public int puppetCount = 6;
    public double eyeHeight = 3.5;
    public double eyeSide = 0;
    public double intensity = 1.0;
    public final Set<String> off = new HashSet<>(); // disabled components
    public final Map<Ability, Long> readyAt = new EnumMap<>(Ability.class);

    private final List<PuppetEntity> puppets = new ArrayList<>();
    private final List<Shard> shards = new ArrayList<>();
    private final List<Copy> copies = new ArrayList<>();
    private final Props.Model eye = new Props.Model();
    private final Props.Model body = new Props.Model();
    private final Props.Model floor = new Props.Model();
    private final Props.Model arena = new Props.Model();
    private final List<Props.Model> floating = new ArrayList<>();

    public boolean active;
    public boolean arenaOn;
    private Vec3 arenaCentre;
    private long arenaUntil, orbitUntil, copiesUntil, dreamUntil;
    private int age;

    private boolean on(String part) { return !off.contains(part); }

    private void sound(ServerPlayer p, net.minecraft.sounds.SoundEvent s, float pitch) {
        if (on("sound")) {
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), s,
                    net.minecraft.sounds.SoundSource.PLAYERS, 1f, pitch);
        }
    }

    public void transform(ServerPlayer p) {
        if (active) return;
        active = true;
        summonPuppets(p, puppetCount);
        sound(p, net.minecraft.sounds.SoundEvents.BEACON_ACTIVATE, 1.4f);
    }

    public void deactivate(ServerPlayer p) {
        cleanup();
        if (p != null) {
            p.removeEffect(MobEffects.INVISIBILITY);
            sound(p, net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE, 1.4f);
        }
    }

    public void cleanup() {
        active = false;
        arenaOn = false;
        arenaUntil = orbitUntil = copiesUntil = dreamUntil = 0;
        puppets.forEach(PuppetEntity::discard);
        shards.forEach(x -> x.model.remove());
        copies.forEach(x -> x.model.remove());
        floating.forEach(Props.Model::remove);
        puppets.clear();
        shards.clear();
        copies.clear();
        floating.clear();
        eye.remove();
        body.remove();
        floor.remove();
        arena.remove();
    }

    // ---- puppets ----

    private static PuppetEntity spawnPuppet(ServerPlayer p, Vec3 offset) {
        ServerLevel level = (ServerLevel) p.level();
        PuppetEntity q = new PuppetEntity(ModEntities.PUPPET, level);
        q.owner = p.getUUID();
        q.offset = offset;
        q.setPos(p.getX(), p.getY() + 1.5, p.getZ());
        level.addFreshEntity(q);
        return q;
    }

    public void summonPuppets(ServerPlayer p, int wanted) {
        int limit = Math.min(wanted, Config.get().maxPuppets);
        puppets.removeIf(q -> !q.isAlive());
        while (puppets.size() < limit) puppets.add(spawnPuppet(p, null));
        while (puppets.size() > limit) dismiss(puppets.size() - 1);
    }

    public boolean dismiss(int index) {
        if (index < 0 || index >= puppets.size()) return false;
        puppets.remove(index).discard();
        return true;
    }

    public void dismissAll() {
        while (!puppets.isEmpty()) dismiss(0);
    }

    /** Pins a puppet at its current spot relative to the player, or releases it. */
    public boolean pin(ServerPlayer p, int index, boolean pinned) {
        if (index < 0 || index >= puppets.size()) return false;
        PuppetEntity q = puppets.get(index);
        q.offset = pinned ? q.position().subtract(p.position()).yRot((float) Math.toRadians(p.getYRot())) : null;
        return true;
    }

    public boolean place(int index, double side, double up, double forward) {
        if (index < 0 || index >= puppets.size()) return false;
        puppets.get(index).offset = new Vec3(side, up, forward);
        return true;
    }

    public int puppetTotal() { return puppets.size(); }

    private static Vec3 local(ServerPlayer p, Vec3 offset) {
        return p.position().add(offset.yRot((float) -Math.toRadians(p.getYRot())));
    }

    private Vec3 slot(ServerPlayer p, int i, PuppetEntity q) {
        if (q.offset != null) return local(p, q.offset);
        int n = puppets.size();
        return switch (formation) {
            case CIRCLE -> {
                double a = age * 0.04 + i * Math.PI * 2 / n;
                yield p.position().add(Math.cos(a) * 2.2, 0.8, Math.sin(a) * 2.2);
            }
            case LINE -> local(p, new Vec3((i - (n - 1) / 2.0) * 0.9, 1.0, -1.8));
            case WINGS -> {
                int rank = i / 2 + 1;
                yield local(p, new Vec3((i % 2 == 0 ? 1 : -1) * rank * 0.9, 0.8 + rank * 0.5, -1.2));
            }
        };
    }

    private void tickPuppets(ServerLevel level, ServerPlayer p) {
        puppets.removeIf(PuppetEntity::isDeadOrDying); // killed; vanilla finishes the death animation
        boolean ultimate = dreamUntil > age;
        for (int i = 0; i < puppets.size(); i++) {
            PuppetEntity q = puppets.get(i);
            if (q.isRemoved() || q.level() != level) { // unloaded, or the player changed dimension
                q.discard();
                q = spawnPuppet(p, q.offset);
                puppets.set(i, q);
            }
            LivingEntity target = null;
            if (!ultimate && behavior == Behavior.ATTACK) {
                target = nearest(level, p.position(), 14, e -> e instanceof Enemy);
            } else if (!ultimate && behavior == Behavior.DEFEND) {
                target = nearest(level, p.position(), 16, e -> threatens(e, p));
            }
            Vec3 goal = target == null ? slot(p, i, q) : target.getEyePosition().add(0, -0.3, 0);
            if (q.position().distanceTo(p.position()) > 24) {
                Vec3 home = slot(p, i, q);
                q.teleportTo(home.x, home.y, home.z);
            }
            Vec3 step = goal.subtract(q.position());
            // stop just short of a target so the punch is visible
            if (target != null && step.length() < 1.1) step = Vec3.ZERO;
            q.setDeltaMovement(step.length() > 0.6 ? step.normalize().scale(0.6) : step);

            float yaw = target == null ? p.getYRot() : (float) Math.toDegrees(Math.atan2(
                    -(target.getX() - q.getX()), target.getZ() - q.getZ()));
            q.setYRot(yaw);
            q.setYBodyRot(yaw);
            q.setYHeadRot(yaw);
            q.setInvisible(!on("puppets"));

            if (q.attackDelay > 0) q.attackDelay--;
            if (target != null && q.attackDelay == 0 && q.position().distanceTo(target.getEyePosition()) < 2) {
                q.playAttack();
                target.hurtServer(level, level.damageSources().mobAttack(q), Config.get().puppetDamage);
                burst(level, target.getEyePosition(), WHITE, 8, 0.3);
                q.attackDelay = 20;
            }
        }
    }

    // ---- abilities ----

    private static boolean isMine(net.minecraft.world.entity.Entity e, ServerPlayer p) {
        return e instanceof PuppetEntity q && p.getUUID().equals(q.owner);
    }

    private static boolean threatens(LivingEntity e, ServerPlayer p) {
        return e instanceof Mob m && (m.getTarget() == p || isMine(m.getTarget(), p));
    }

    private static LivingEntity nearest(ServerLevel level, Vec3 from, double range,
                                        java.util.function.Predicate<LivingEntity> test) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(from, from).inflate(range),
                        e -> e.isAlive() && test.test(e)).stream()
                .min(Comparator.comparingDouble(e -> e.distanceToSqr(from))).orElse(null);
    }

    private static List<LivingEntity> foes(ServerLevel level, ServerPlayer p, Vec3 centre, double range) {
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(centre, centre).inflate(range),
                e -> e != p && e.isAlive() && (e instanceof Enemy || threatens(e, p)));
    }

    private static void hurt(ServerLevel level, ServerPlayer p, LivingEntity target, float amount) {
        target.hurtServer(level, level.damageSources().indirectMagic(p, p), amount);
    }

    private void burst(ServerLevel level, Vec3 at, DustParticleOptions dust, int count, double spread) {
        if (!on("particles")) return;
        level.sendParticles(dust, at.x, at.y, at.z, (int) Math.ceil(count * intensity), spread, spread, spread, 0);
    }

    private void beam(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 d = to.subtract(from);
        int steps = (int) (d.length() * 3);
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.add(d.scale(i / (double) Math.max(1, steps)));
            burst(level, at, i % 3 == 0 ? WHITE : BLUE, 2, 0.05);
        }
    }

    private Vec3 eyePos(ServerPlayer p) {
        double height = dreamUntil > age ? eyeHeight + 6 : eyeHeight;
        return local(p, new Vec3(eyeSide, height + Math.sin(age * 0.07) * 0.15, -0.8));
    }

    private LivingEntity eyeTarget(ServerLevel level, ServerPlayer p) {
        return switch (targeting) {
            case NEAREST -> nearest(level, p.position(), 32, e -> e != p && e instanceof Enemy);
            case THREATS -> nearest(level, p.position(), 32, e -> threatens(e, p));
            case LOOKED_AT -> {
                Vec3 from = p.getEyePosition();
                Vec3 look = p.getLookAngle();
                yield nearest(level, from, 40, e -> e != p && !isMine(e, p) && p.hasLineOfSight(e)
                        && e.getBoundingBox().getCenter().subtract(from).normalize().dot(look) > 0.97);
            }
        };
    }

    /** Returns false if the ability had nothing to do, so no cooldown is charged. */
    public boolean use(ServerPlayer p, Ability ability) {
        ServerLevel level = (ServerLevel) p.level();
        Config cfg = Config.get();
        switch (ability) {
            case EYE -> {
                LivingEntity target = eyeTarget(level, p);
                if (target == null) return false;
                beam(level, eyePos(p), target.getBoundingBox().getCenter());
                hurt(level, p, target, cfg.eyeDamage);
                sound(p, net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT, 1.8f);
            }
            case RUPTURE -> {
                Vec3 look = p.getLookAngle();
                for (int i = -3; i <= 3; i++) {
                    Vec3 dir = look.yRot(i * 0.12f);
                    shards.add(new Shard(p.getEyePosition().add(dir), dir.scale(cfg.shardSpeed)));
                }
                sound(p, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_BREAK, 0.7f);
            }
            case PUPPETS -> {
                summonPuppets(p, puppetCount);
                sound(p, net.minecraft.sounds.SoundEvents.ILLUSIONER_CAST_SPELL, 1.3f);
            }
            case ORBIT -> {
                orbitUntil = age + 160;
                sound(p, net.minecraft.sounds.SoundEvents.TRIDENT_RIPTIDE_1.value(), 1.2f);
            }
            case DREAMSCAPE -> {
                startArena(p, age + 400);
                sound(p, net.minecraft.sounds.SoundEvents.PORTAL_TRIGGER, 1.6f);
            }
            case REALITY -> {
                copies.forEach(c -> c.model.remove());
                copies.clear();
                for (int i = 0; i < 4; i++) {
                    double a = i * Math.PI / 2 + 0.6;
                    copies.add(new Copy(p.position().add(Math.cos(a) * 3, 0, Math.sin(a) * 3), p.getYRot()));
                }
                copiesUntil = age + 200;
                sound(p, net.minecraft.sounds.SoundEvents.ILLUSIONER_MIRROR_MOVE, 1f);
            }
            case DREAMSTATE -> {
                int ticks = cfg.dreamStateSeconds * 20;
                dreamUntil = age + ticks;
                startArena(p, dreamUntil);
                summonPuppets(p, cfg.maxPuppets);
                for (int i = 0; i < 24; i++) floating.add(new Props.Model());
                sound(p, net.minecraft.sounds.SoundEvents.END_PORTAL_SPAWN, 1.2f);
            }
        }
        return true;
    }

    /** Visual distortion: disorients nearby foes and ripples the air. */
    public void distort(ServerPlayer p) {
        ServerLevel level = (ServerLevel) p.level();
        for (LivingEntity e : foes(level, p, p.position(), 12)) {
            e.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 120, 0));
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 120, 2));
        }
        for (int i = 0; i < 200; i++) {
            double a = i * 0.31, r = 1 + i * 0.05;
            burst(level, p.position().add(Math.cos(a) * r, 0.3 + (i % 20) * 0.1, Math.sin(a) * r),
                    i % 2 == 0 ? BLUE : WHITE, 1, 0);
        }
    }

    public void startArena(ServerPlayer p, long until) {
        arena.remove();
        arenaOn = true;
        arenaCentre = p.position();
        arenaUntil = until;
    }

    public void toggleArena(ServerPlayer p) {
        if (arenaOn) {
            arenaOn = false;
            arena.remove();
        } else {
            startArena(p, Long.MAX_VALUE);
        }
    }

    // ---- per tick ----

    public void tick(ServerPlayer p) {
        age++;
        ServerLevel level = (ServerLevel) p.level();
        Config cfg = Config.get();
        boolean ultimate = dreamUntil > age;
        Vec3 pos = p.position();
        float yaw = p.getYRot();

        if (on("body")) {
            p.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, false, false, false));
            body.show(level, pos, yaw, Props.body());
        } else {
            body.remove();
            p.removeEffect(MobEffects.INVISIBILITY);
        }

        if (on("eye") || ultimate) eye.show(level, eyePos(p), yaw, Props.eye(true));
        else eye.remove();

        if (on("platform")) floor.show(level, pos.add(0, 0.03, 0), 0, Props.platform(3, 1));
        else floor.remove();

        if (arenaOn && age >= arenaUntil) {
            arenaOn = false;
            arena.remove();
        }
        if (arenaOn && on("platform")) {
            arena.show(level, arenaCentre.add(0, 0.015, 0), 0, Props.platform(cfg.arenaRadius, 5));
        } else {
            arena.remove();
        }

        boolean animate = on("animations");
        if (on("rings") && age % 3 == 0) {
            double spin = animate ? age * 0.08 : 0;
            for (int ring = 0; ring < 3; ring++) {
                for (int i = 0; i < 24; i++) {
                    double a = spin * (ring == 1 ? -1 : 1) + i * Math.PI / 12;
                    Vec3 point = new Vec3(Math.cos(a) * cfg.ringSize, 0, Math.sin(a) * cfg.ringSize)
                            .xRot((ring - 1) * 0.45f);
                    burst(level, pos.add(point).add(0, 1.0, 0), BLUE, 1, 0);
                }
            }
        }

        // ambient shards around the body
        if (on("shards") && age % 4 == 0) {
            for (int i = 0; i < 6; i++) {
                double a = (animate ? age * 0.05 : 0) + i * Math.PI / 3;
                Vec3 at = pos.add(Math.cos(a) * 1.4, 1.2 + Math.sin(a * 2 + i) * 0.7, Math.sin(a) * 1.4);
                burst(level, at, WHITE, 3, 0.07);
            }
        }

        if (orbitUntil > age) {
            double r = cfg.ringSize + 1.5;
            for (int i = 0; i < 16; i++) {
                double a = age * 0.3 + i * Math.PI / 8;
                burst(level, pos.add(Math.cos(a) * r, 0.9, Math.sin(a) * r), i % 4 == 0 ? WHITE : BLUE, 3, 0.1);
            }
            if (age % 10 == 0) {
                for (LivingEntity e : foes(level, p, pos, r + 1)) {
                    if (e.distanceTo(p) <= r + 1) hurt(level, p, e, cfg.orbitDamage);
                }
            }
        }

        tickPuppets(level, p);
        tickShards(level, p);
        tickCopies(level, p);
        if (ultimate) tickUltimate(level, p);
        else if (!floating.isEmpty()) {
            floating.forEach(Props.Model::remove);
            floating.clear();
        }
    }

    private void tickShards(ServerLevel level, ServerPlayer p) {
        for (Iterator<Shard> it = shards.iterator(); it.hasNext(); ) {
            Shard s = it.next();
            s.pos = s.pos.add(s.velocity);
            s.model.show(level, s.pos, p.getYRot(), Props.shard());
            burst(level, s.pos, WHITE, 2, 0.05);
            LivingEntity hit = nearest(level, s.pos, 1.0, e -> e != p && !isMine(e, p));
            if (hit != null) hurt(level, p, hit, Config.get().shardDamage);
            boolean wall = !level.getBlockState(net.minecraft.core.BlockPos.containing(s.pos)).isAir();
            if (hit != null || wall || --s.life <= 0) {
                s.model.remove();
                it.remove();
            }
        }
    }

    private void tickCopies(ServerLevel level, ServerPlayer p) {
        if (copies.isEmpty()) return;
        if (age >= copiesUntil) {
            copies.forEach(c -> {
                burst(level, c.pos.add(0, 1, 0), BLUE, 30, 0.4);
                c.model.remove();
            });
            copies.clear();
            return;
        }
        copies.forEach(c -> c.model.show(level, c.pos, c.yaw, Props.body()));
        // mobs lose track of the real player
        if (age % 10 == 0) {
            for (LivingEntity e : foes(level, p, p.position(), 20)) {
                if (e instanceof Mob m && m.getTarget() == p) m.setTarget(null);
            }
        }
    }

    private void tickUltimate(ServerLevel level, ServerPlayer p) {
        Config cfg = Config.get();
        if (on("darkness") && age % 20 == 0) {
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false, false));
        }
        for (int i = 0; i < floating.size(); i++) {
            double a = i * 2.4 + age * 0.01;
            double r = 8 + (i % 6) * (cfg.arenaRadius - 8) / 6.0;
            Vec3 at = arenaCentre.add(Math.cos(a) * r, 7 + (i % 5) * 2, Math.sin(a) * r);
            floating.get(i).show(level, at, (float) (age * 4 + i * 30), Props.shard());
        }
        // expanding rings
        if (age % 3 == 0) {
            double r = (age % 60) / 60.0 * cfg.arenaRadius;
            for (int i = 0; i < 80; i++) {
                double a = i * Math.PI / 40;
                burst(level, arenaCentre.add(Math.cos(a) * r, 0.4, Math.sin(a) * r), BLUE, 1, 0);
            }
        }
        if (age % 20 == 0) {
            foes(level, p, arenaCentre, cfg.arenaRadius).stream()
                    .filter(e -> e.position().distanceTo(arenaCentre) <= cfg.arenaRadius)
                    .limit(5)
                    .forEach(e -> {
                        beam(level, eyePos(p), e.getBoundingBox().getCenter());
                        hurt(level, p, e, cfg.ultimateDamage);
                    });
        }
    }

    public String status() {
        return "Form: " + (active ? "ON" : "off") + " | Puppets " + puppets.size() + "/" + puppetCount
                + " " + behavior.name().toLowerCase(Locale.ROOT) + " | Eye: "
                + targeting.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Seconds left on each recharging ability, shown in the menu. */
    public String cooldowns(long now) {
        StringJoiner out = new StringJoiner(", ");
        readyAt.forEach((ability, at) -> {
            if (at > now) out.add(ability.title + " " + (at - now + 19) / 20 + "s");
        });
        return out.length() == 0 ? "All abilities ready" : "Recharging: " + out;
    }

    public static Component msg(String text) {
        return Component.literal("§b[Illusionary] §f" + text);
    }
}

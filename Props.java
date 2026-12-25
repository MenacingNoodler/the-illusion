package com.illusionary;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Builds models out of vanilla block displays. Displays have no collision and
 * never change the world, so nothing needs to be restored afterwards.
 */
public final class Props {
    public static final String TAG = "illusionary_fx";
    private static List<Entity> capture;

    /** Called by the entity load event; collects the displays we are summoning. */
    static boolean captured(Entity e) {
        if (capture == null) return false;
        capture.add(e);
        return true;
    }

    /** One box, given by its centre and size, relative to the model's anchor. */
    public record Box(String block, double x, double y, double z, double w, double h, double d) {}

    public static final class Model {
        private final List<Entity> parts = new ArrayList<>();
        private ServerLevel level;

        /** Spawns the model if needed, otherwise moves it. */
        public void show(ServerLevel where, Vec3 pos, float yaw, List<Box> boxes) {
            if (level != where || parts.size() != boxes.size() || parts.stream().anyMatch(Entity::isRemoved)) {
                remove();
                level = where;
                spawn(where, pos, boxes);
            }
            for (Entity e : parts) {
                e.setPos(pos.x, pos.y, pos.z);
                e.setYRot(yaw);
            }
        }

        private void spawn(ServerLevel where, Vec3 pos, List<Box> boxes) {
            MinecraftServer server = where.getServer();
            var source = server.createCommandSourceStack().withLevel(where).withSuppressedOutput();
            capture = parts;
            try {
                for (Box b : boxes) {
                    server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT,
                            "summon minecraft:block_display %.3f %.3f %.3f {Tags:[\"%s\"],teleport_duration:2,"
                            + "brightness:{sky:15,block:15},block_state:{Name:\"minecraft:%s\"},"
                            + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],"
                            + "translation:[%.3ff,%.3ff,%.3ff],scale:[%.3ff,%.3ff,%.3ff]}}",
                            pos.x, pos.y, pos.z, TAG, b.block(),
                            b.x() - b.w() / 2, b.y() - b.h() / 2, b.z() - b.d() / 2, b.w(), b.h(), b.d()));
                }
            } finally {
                capture = null;
            }
        }

        public void remove() {
            parts.forEach(Entity::discard);
            parts.clear();
        }
    }

    // ---- model shapes ----

    public static List<Box> eye(boolean open) {
        double h = open ? 1.0 : 0.45;
        return List.of(
                new Box("white_concrete", 0, 0, 0, 3.0, 1.0 * h, 0.5),
                new Box("white_concrete", 0, 0, -0.02, 2.2, 1.7 * h, 0.45),
                new Box("light_blue_concrete", 0, 0, 0.27, 1.2, 1.2 * h, 0.08),
                new Box("blue_concrete", 0, 0, 0.32, 0.8, 0.8 * h, 0.08),
                new Box("black_concrete", 0, 0, 0.37, 0.35, 0.6 * h, 0.08),
                new Box("sea_lantern", 0.22, 0.2 * h, 0.42, 0.15, 0.15, 0.04));
    }

    public static List<Box> shard() {
        return List.of(
                new Box("white_concrete", 0, 0, 0, 0.14, 0.7, 0.14),
                new Box("quartz_block", 0, 0, 0, 0.26, 0.3, 0.26));
    }

    /** The player's aura body, also used for False Reality copies. */
    public static List<Box> body() {
        return List.of(
                new Box("white_concrete", 0, 1.62, 0, 0.5, 0.5, 0.5),
                new Box("light_blue_concrete", 0, 1.05, 0, 0.5, 0.65, 0.26),
                new Box("white_concrete", -0.36, 1.05, 0, 0.18, 0.68, 0.2),
                new Box("white_concrete", 0.36, 1.05, 0, 0.18, 0.68, 0.2),
                new Box("blue_concrete", -0.13, 0.36, 0, 0.22, 0.72, 0.22),
                new Box("blue_concrete", 0.13, 0.36, 0, 0.22, 0.72, 0.22));
    }

    public static List<Box> platform(int radius, double tile) {
        List<Box> out = new ArrayList<>();
        int n = (int) Math.ceil(radius / tile);
        for (int x = -n; x <= n; x++) {
            for (int z = -n; z <= n; z++) {
                if (Math.hypot(x, z) * tile > radius) continue;
                String block = ((x + z) & 1) == 0 ? "blue_concrete" : "white_concrete";
                out.add(new Box(block, x * tile, 0, z * tile, tile, 0.02, tile));
            }
        }
        return out;
    }
}

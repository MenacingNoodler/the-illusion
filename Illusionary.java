package com.illusionary;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

public class Illusionary implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("illusionary");
    private static final Map<UUID, Aura> AURAS = new HashMap<>();
    private static final List<Entity> ORPHANS = new ArrayList<>();
    private static final Set<String> COMPONENTS = Set.of("body", "eye", "puppets", "rings", "shards",
            "platform", "particles", "sound", "animations", "darkness");

    @Override
    public void onInitialize() {
        Config.load();
        ModEntities.init();
        PayloadTypeRegistry.playS2C().register(OpenScreenPayload.TYPE, OpenScreenPayload.CODEC);
        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(commands()));

        // displays left over from a crash or unloaded chunk get removed
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (!Props.captured(entity) && entity.getTags().contains(Props.TAG)) ORPHANS.add(entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            ORPHANS.forEach(Entity::discard);
            ORPHANS.clear();
            AURAS.forEach((id, aura) -> {
                ServerPlayer p = server.getPlayerList().getPlayer(id);
                if (p == null || !aura.active) return;
                if (!p.isAlive() || p.isSpectator()) aura.deactivate(p);
                else aura.tick(p);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            Aura aura = AURAS.get(handler.player.getUUID());
            if (aura != null) aura.deactivate(handler.player);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            AURAS.values().forEach(Aura::cleanup);
            AURAS.clear();
        });
    }

    private interface Action {
        void run(ServerPlayer player, Aura aura) throws CommandSyntaxException;
    }

    private static int run(CommandContext<CommandSourceStack> ctx, Action action) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        action.run(p, AURAS.computeIfAbsent(p.getUUID(), id -> new Aura()));
        return 1;
    }

    private static void say(ServerPlayer p, String text) {
        p.displayClientMessage(Aura.msg(text), true);
    }

    private static boolean needsForm(ServerPlayer p, Aura a) {
        if (!a.active) say(p, "Transform first: /illusionary transform");
        return !a.active;
    }

    private static void open(ServerPlayer p, Aura a, String page) {
        if (ServerPlayNetworking.canSend(p, OpenScreenPayload.TYPE)) {
            ServerPlayNetworking.send(p, new OpenScreenPayload(page,
                    page.equals("abilities") ? a.cooldowns(p.level().getGameTime()) : a.status()));
        } else {
            say(p, "Install the mod on your client to use the menu.");
        }
    }

    private static void useAbility(ServerPlayer p, Aura a, Ability ability) {
        if (needsForm(p, a)) return;
        Config cfg = Config.get();
        if (!cfg.allowed.getOrDefault(ability.id, true)) {
            say(p, ability.title + " is disabled on this server.");
            return;
        }
        long now = p.level().getGameTime();
        long left = a.readyAt.getOrDefault(ability, 0L) - now;
        if (left > 0) {
            say(p, ability.title + " ready in " + (left + 19) / 20 + "s");
        } else if (a.use(p, ability)) {
            a.readyAt.put(ability, now + 20L * cfg.cooldowns.getOrDefault(ability.id, ability.defaultCooldown));
            say(p, ability.title);
        } else {
            say(p, "No target.");
        }
    }

    private static <E extends Enum<E>> LiteralArgumentBuilder<CommandSourceStack> choice(
            String name, E[] values, java.util.function.BiConsumer<Aura, E> set) {
        var node = literal(name);
        for (E value : values) {
            String id = value.name().toLowerCase(Locale.ROOT);
            node.then(literal(id).executes(c -> run(c, (p, a) -> {
                set.accept(a, value);
                say(p, name + ": " + id);
            })));
        }
        return node;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> page(String name) {
        return literal(name).executes(c -> run(c, (p, a) -> open(p, a, name)));
    }

    private static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var root = literal("illusionary").executes(c -> run(c, (p, a) -> open(p, a, "main")));

        root.then(literal("transform").executes(c -> run(c, (p, a) -> {
            a.transform(p);
            say(p, "The dream is yours.");
        })));
        root.then(literal("deactivate").executes(c -> run(c, (p, a) -> {
            a.deactivate(p);
            say(p, "You wake up.");
        })));
        root.then(literal("dreamstate").executes(c -> run(c, (p, a) -> useAbility(p, a, Ability.DREAMSTATE))));
        root.then(literal("arena").executes(c -> run(c, (p, a) -> {
            if (needsForm(p, a)) return;
            if (!Config.get().allowed.getOrDefault("dreamscape", true)) {
                say(p, "The arena is disabled on this server.");
                return;
            }
            a.toggleArena(p);
            say(p, "Arena " + (a.arenaOn ? "on" : "off"));
        })));
        root.then(literal("distort").executes(c -> run(c, (p, a) -> {
            if (needsForm(p, a)) return;
            long now = p.level().getGameTime();
            // shares the False Reality cooldown and permission
            if (!Config.get().allowed.getOrDefault("reality", true)) say(p, "Illusions are disabled.");
            else if (a.readyAt.getOrDefault(Ability.REALITY, 0L) > now) say(p, "Illusions are recharging.");
            else {
                a.distort(p);
                a.readyAt.put(Ability.REALITY, now + 20L * Config.get().cooldowns.get("reality"));
            }
        })));

        var use = literal("use");
        for (Ability ability : Ability.values()) {
            use.then(literal(ability.id).executes(c -> run(c, (p, a) -> useAbility(p, a, ability))));
        }
        root.then(use);

        // eye
        var eye = page("eye");
        eye.then(literal("toggle").executes(c -> run(c, (p, a) -> toggle(p, a, "eye"))));
        eye.then(choice("target", Aura.Targeting.values(), (a, v) -> a.targeting = v));
        eye.then(literal("height").then(argument("blocks", DoubleArgumentType.doubleArg(2, 8)).executes(
                c -> run(c, (p, a) -> a.eyeHeight = DoubleArgumentType.getDouble(c, "blocks")))));
        eye.then(literal("side").then(argument("blocks", DoubleArgumentType.doubleArg(-5, 5)).executes(
                c -> run(c, (p, a) -> a.eyeSide = DoubleArgumentType.getDouble(c, "blocks")))));
        eye.then(literal("move").then(argument("dy", DoubleArgumentType.doubleArg(-1, 1))
                .then(argument("dx", DoubleArgumentType.doubleArg(-1, 1)).executes(c -> run(c, (p, a) -> {
                    a.eyeHeight = Math.max(2, Math.min(8, a.eyeHeight + DoubleArgumentType.getDouble(c, "dy")));
                    a.eyeSide = Math.max(-5, Math.min(5, a.eyeSide + DoubleArgumentType.getDouble(c, "dx")));
                })))));
        root.then(eye);

        // puppets
        var puppets = page("puppets");
        puppets.then(literal("summon").executes(c -> run(c, (p, a) -> useAbility(p, a, Ability.PUPPETS))));
        puppets.then(literal("dismiss").executes(c -> run(c, (p, a) -> a.dismissAll()))
                .then(argument("number", IntegerArgumentType.integer(1, 12)).executes(c -> run(c, (p, a) -> {
                    if (!a.dismiss(IntegerArgumentType.getInteger(c, "number") - 1)) say(p, "No such puppet.");
                }))));
        puppets.then(literal("count").then(argument("n", IntegerArgumentType.integer(0, 12)).executes(
                c -> run(c, (p, a) -> setCount(p, a, IntegerArgumentType.getInteger(c, "n"))))));
        puppets.then(literal("more").executes(c -> run(c, (p, a) -> setCount(p, a, a.puppetCount + 1))));
        puppets.then(literal("fewer").executes(c -> run(c, (p, a) -> setCount(p, a, a.puppetCount - 1))));
        puppets.then(choice("behavior", Aura.Behavior.values(), (a, v) -> a.behavior = v));
        puppets.then(choice("formation", Aura.Formation.values(), (a, v) -> a.formation = v));
        for (String mode : List.of("pin", "unpin")) {
            puppets.then(literal(mode).then(argument("number", IntegerArgumentType.integer(1, 12)).executes(
                    c -> run(c, (p, a) -> {
                        if (!a.pin(p, IntegerArgumentType.getInteger(c, "number") - 1, mode.equals("pin"))) {
                            say(p, "No such puppet.");
                        }
                    }))));
        }
        puppets.then(literal("place").then(argument("number", IntegerArgumentType.integer(1, 12))
                .then(argument("side", DoubleArgumentType.doubleArg(-8, 8))
                .then(argument("up", DoubleArgumentType.doubleArg(-2, 8))
                .then(argument("forward", DoubleArgumentType.doubleArg(-8, 8)).executes(c -> run(c, (p, a) -> {
                    if (!a.place(IntegerArgumentType.getInteger(c, "number") - 1,
                            DoubleArgumentType.getDouble(c, "side"), DoubleArgumentType.getDouble(c, "up"),
                            DoubleArgumentType.getDouble(c, "forward"))) say(p, "No such puppet.");
                })))))));
        root.then(puppets);

        root.then(page("abilities"));
        root.then(page("illusions"));
        root.then(page("dream"));
        root.then(page("effects"));

        root.then(literal("toggle").then(argument("part", StringArgumentType.word())
                .suggests((c, b) -> {
                    COMPONENTS.forEach(b::suggest);
                    return b.buildFuture();
                })
                .executes(c -> run(c, (p, a) -> toggle(p, a, StringArgumentType.getString(c, "part"))))));
        root.then(literal("intensity").then(argument("value", DoubleArgumentType.doubleArg(0.25, 3)).executes(
                c -> run(c, (p, a) -> {
                    a.intensity = DoubleArgumentType.getDouble(c, "value");
                    say(p, "Visual intensity " + a.intensity);
                }))));

        // admin
        root.then(literal("reload").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> {
            Config.load();
            c.getSource().sendSuccess(() -> Aura.msg("Config reloaded."), true);
            return 1;
        }));
        var cooldown = literal("cooldown").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        var allow = literal("allow").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (Ability ability : Ability.values()) {
            cooldown.then(literal(ability.id).then(argument("seconds", IntegerArgumentType.integer(0, 3600))
                    .executes(c -> {
                        Config.get().cooldowns.put(ability.id, IntegerArgumentType.getInteger(c, "seconds"));
                        Config.get().save();
                        c.getSource().sendSuccess(() -> Aura.msg("Cooldown saved."), true);
                        return 1;
                    })));
            var node = literal(ability.id);
            for (boolean value : new boolean[]{true, false}) {
                node.then(literal(String.valueOf(value)).executes(c -> {
                    Config.get().allowed.put(ability.id, value);
                    Config.get().save();
                    c.getSource().sendSuccess(() -> Aura.msg(ability.title + " allowed: " + value), true);
                    return 1;
                }));
            }
            allow.then(node);
        }
        root.then(cooldown);
        root.then(allow);
        return root;
    }

    private static void setCount(ServerPlayer p, Aura a, int n) {
        a.puppetCount = Math.max(0, Math.min(Config.get().maxPuppets, n));
        if (a.active && a.puppetTotal() > a.puppetCount) a.summonPuppets(p, a.puppetCount);
        say(p, "Puppet count: " + a.puppetCount + " (use Summon to add)");
    }

    private static void toggle(ServerPlayer p, Aura a, String part) {
        if (!COMPONENTS.contains(part)) {
            say(p, "Unknown part: " + part);
            return;
        }
        boolean enabled = a.off.remove(part);
        if (!enabled) a.off.add(part);
        say(p, part + ": " + (enabled ? "on" : "off"));
    }
}

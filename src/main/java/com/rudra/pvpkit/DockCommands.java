package com.rudra.pvpkit;

import static net.minecraft.server.command.CommandManager.argument;
import static net.minecraft.server.command.CommandManager.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * All commands, registered from {@link DockMod} via Fabric API
 * {@code CommandRegistrationCallback}:
 *
 * <ul>
 *   <li>{@code /dockkit} and {@code /pvpkit} — enchanted netherite PvP kit,
 *       armour auto-equipped (10-second cooldown).</li>
 *   <li>{@code /dock spawn [n]} — spawn 1–5 Dock bots (default 1).</li>
 *   <li>{@code /dock remove} — remove every living Dock bot.</li>
 *   <li>{@code /dock arena} — build a circular obsidian training ground.</li>
 *   <li>{@code /dock shop} — summon the diamond shopkeeper.</li>
 *   <li>{@code /dock help} (or just {@code /dock}) — list the commands.</li>
 * </ul>
 *
 * <p>All commands are permission level 0 (any player can use them) so the
 * mod works in singleplayer without cheats enabled and on small servers.
 * Server owners who want to restrict them can do so with a permissions
 * mod.</p>
 */
public final class DockCommands {
	private DockCommands() {
	}

	/** Max bots from one /dock spawn command. */
	public static final int MAX_SPAWN = 5;

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
		dispatcher.register(literal("dockkit").executes(DockCommands::giveKit));
		dispatcher.register(literal("pvpkit")
				.then(literal("save").executes(DockCommands::saveKit))
				.then(literal("custom").executes(DockCommands::giveCustomKit))
				.then(literal("default").executes(DockCommands::giveKit))
				.executes(DockCommands::giveKit));

		dispatcher.register(literal("dock")
				.then(literal("spawn")
						.then(argument("count", IntegerArgumentType.integer(1, MAX_SPAWN))
								.executes(DockCommands::spawnBots))
						.executes(DockCommands::spawnBot))
				.then(literal("remove").executes(DockCommands::removeBots))
				.then(literal("arena")
						.then(literal("remove").executes(DockCommands::removeArena))
						.executes(DockCommands::buildArena))
				.then(literal("shop").executes(DockCommands::summonShop))
				.then(literal("help").executes(DockCommands::help))
				.executes(DockCommands::help));
	}

	private static ServerPlayerEntity player(CommandContext<ServerCommandSource> ctx) {
		return ctx.getSource().getPlayer();
	}

	private static int giveKit(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can take the PvP kit."));
			return 0;
		}
		PvpKit.give(player);
		return 1;
	}

	private static int saveKit(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can save a custom kit."));
			return 0;
		}
		if (CustomKit.save(player)) {
			player.sendMessage(Text.literal(
					"§6§lPvP BOT §r§a— custom kit saved! Use /pvpkit custom to load it back."), false);
			return 1;
		}
		ctx.getSource().sendError(Text.literal("Could not save your custom kit."));
		return 0;
	}

	private static int giveCustomKit(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can take a custom kit."));
			return 0;
		}
		CustomKit.give(player);
		return 1;
	}

	private static int spawnBot(CommandContext<ServerCommandSource> ctx) {
		return spawnCount(ctx, 1);
	}

	private static int spawnBots(CommandContext<ServerCommandSource> ctx) {
		int count = IntegerArgumentType.getInteger(ctx, "count");
		return spawnCount(ctx, count);
	}

	private static int spawnCount(CommandContext<ServerCommandSource> ctx, int count) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can spawn Dock."));
			return 0;
		}
		int spawned = 0;
		for (int i = 0; i < count; i++) {
			if (DockBot.spawn(player) != null) {
				spawned++;
			}
		}
		if (spawned == 0) {
			ctx.getSource().sendError(Text.literal("Could not spawn Dock."));
			return 0;
		}
		int spawnedFinal = spawned;
		ctx.getSource().sendFeedback(
				() -> Text.literal("§6Spawned " + spawnedFinal + " Dock bot(s). Fight like a pro!"), false);
		return spawned;
	}

	private static int removeBots(CommandContext<ServerCommandSource> ctx) {
		int removed = DockBot.removeAll(ctx.getSource().getServer());
		ctx.getSource().sendFeedback(() -> Text.literal("§6Removed " + removed + " Dock bot(s)."), false);
		return 1;
	}

	private static int buildArena(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can build the arena."));
			return 0;
		}
		DockArena.build(player);
		return 1;
	}

	private static int removeArena(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can clear the arena."));
			return 0;
		}
		DockArena.remove(player);
		return 1;
	}

	private static int summonShop(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can summon the shopkeeper."));
			return 0;
		}
		return DockShop.summon(player) != null ? 1 : 0;
	}

	private static int help(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource src = ctx.getSource();
		src.sendFeedback(() -> Text.literal("§6§l— Dock / PvP BOT —"), false);
		src.sendFeedback(() -> Text.literal("§e/dockkit §r(or §e/pvpkit§r) — enchanted netherite PvP kit, armour auto-equipped (10s cooldown)"), false);
		src.sendFeedback(() -> Text.literal("§e/pvpkit save §r— save your current inventory/armour as your custom kit"), false);
		src.sendFeedback(() -> Text.literal("§e/pvpkit custom §r— load your saved custom kit (10s cooldown)"), false);
		src.sendFeedback(() -> Text.literal("§e/pvpkit default §r— back to the standard netherite kit"), false);
		src.sendFeedback(() -> Text.literal("§e/dock spawn [n] §r— spawn 1–5 Dock bots (default 1)"), false);
		src.sendFeedback(() -> Text.literal("§e/dock remove §r— remove all Dock bots"), false);
		src.sendFeedback(() -> Text.literal("§e/dock arena §r— build the big colosseum arena (68x52, protected)"), false);
		src.sendFeedback(() -> Text.literal("§e/dock arena remove §r— clear the last arena built"), false);
		src.sendFeedback(() -> Text.literal("§e/dock shop §r— summon the shopkeepers (item shop + Diamond Dock, unlimited diamonds)"), false);
		src.sendFeedback(() -> Text.literal("§e/dock help §r— this list"), false);
		return 1;
	}
}

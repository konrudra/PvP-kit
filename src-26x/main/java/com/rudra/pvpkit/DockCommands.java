package com.rudra.pvpkit;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * All commands, registered from {@link DockMod} via Fabric API
 * {@code CommandRegistrationCallback} (26.x build):
 *
 * <ul>
 *   <li>{@code /dockkit} and {@code /pvpkit} — enchanted netherite PvP kit
 *       (10-second cooldown). The armour is equipped on you automatically.</li>
 *   <li>{@code /dock spawn [n]} — spawn Dock, the fighting bot (1 by
 *       default, up to 5 at once).</li>
 *   <li>{@code /dock remove} — remove every living Dock bot.</li>
 *   <li>{@code /dock arena} — build a circular obsidian training arena
 *       around you.</li>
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

	/** Maximum Dock bots from one /dock spawn command. */
	public static final int MAX_SPAWN = 5;

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(literal("dockkit").executes(DockCommands::giveKit));
		dispatcher.register(literal("pvpkit").executes(DockCommands::giveKit));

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

	private static ServerPlayer player(CommandContext<CommandSourceStack> ctx) {
		return ctx.getSource().getPlayer();
	}

	private static int giveKit(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can take the PvP kit."));
			return 0;
		}
		PvpKit.give(player);
		return 1;
	}

	private static int spawnBot(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can spawn Dock."));
			return 0;
		}
		return DockBot.spawn(player) != null ? 1 : 0;
	}

	private static int spawnBots(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can spawn Dock."));
			return 0;
		}
		int count = IntegerArgumentType.getInteger(ctx, "count");
		int spawned = 0;
		for (int i = 0; i < count; i++) {
			if (DockBot.spawn(player) != null) {
				spawned++;
			}
		}
		return spawned > 0 ? 1 : 0;
	}

	private static int removeBots(CommandContext<CommandSourceStack> ctx) {
		int removed = DockBot.removeAll(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal("§6Removed " + removed + " Dock bot(s)."), false);
		return 1;
	}

	private static int buildArena(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can build the arena."));
			return 0;
		}
		DockArena.build(player);
		return 1;
	}

	private static int removeArena(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can clear the arena."));
			return 0;
		}
		DockArena.remove(player);
		return 1;
	}

	private static int summonShop(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can summon the shopkeeper."));
			return 0;
		}
		return DockShop.summon(player) != null ? 1 : 0;
	}

	private static int help(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack src = ctx.getSource();
		src.sendSuccess(() -> Component.literal("§6§l— Dock / PvP BOT —"), false);
		src.sendSuccess(() -> Component.literal("§e/dockkit §r(or §e/pvpkit§r) — enchanted netherite PvP kit, armour auto-equipped (10s cooldown)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock spawn [1-5] §r— spawn Dock, the fighting bot (default 1, max 5)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock remove §r— remove all Dock bots"), false);
		src.sendSuccess(() -> Component.literal("§e/dock arena §r— build a circular obsidian training arena (radius 15)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock arena remove §r— clear the last arena built"), false);
		src.sendSuccess(() -> Component.literal("§e/dock shop §r— summon the diamond shopkeeper"), false);
		src.sendSuccess(() -> Component.literal("§e/dock help §r— this list"), false);
		return 1;
	}
}

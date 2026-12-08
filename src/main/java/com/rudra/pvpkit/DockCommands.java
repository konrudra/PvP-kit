package com.rudra.pvpkit;

import static net.minecraft.server.command.CommandManager.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;

/**
 * All commands, registered from {@link DockMod} via Fabric API
 * {@code CommandRegistrationCallback}:
 *
 * <ul>
 *   <li>{@code /dockkit} and {@code /pvpkit} — enchanted netherite PvP kit
 *       (10-second cooldown).</li>
 *   <li>{@code /dock spawn} — spawn the fighting bot Dock.</li>
 *   <li>{@code /dock remove} — remove every living Dock bot.</li>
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

	public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
		dispatcher.register(literal("dockkit").executes(DockCommands::giveKit));
		dispatcher.register(literal("pvpkit").executes(DockCommands::giveKit));

		dispatcher.register(literal("dock")
				.then(literal("spawn").executes(DockCommands::spawnBot))
				.then(literal("remove").executes(DockCommands::removeBots))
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

	private static int spawnBot(CommandContext<ServerCommandSource> ctx) {
		ServerPlayerEntity player = player(ctx);
		if (player == null) {
			ctx.getSource().sendError(Text.literal("Only a player can spawn Dock."));
			return 0;
		}
		return DockBot.spawn(player) != null ? 1 : 0;
	}

	private static int removeBots(CommandContext<ServerCommandSource> ctx) {
		int removed = DockBot.removeAll(ctx.getSource().getServer());
		ctx.getSource().sendFeedback(() -> Text.literal("§6Removed " + removed + " Dock bot(s)."), false);
		return 1;
	}

	private static int help(CommandContext<ServerCommandSource> ctx) {
		ServerCommandSource src = ctx.getSource();
		src.sendFeedback(() -> Text.literal("§6§l— Dock / PvP Kit —"), false);
		src.sendFeedback(() -> Text.literal("§e/dockkit §r(or §e/pvpkit§r) — enchanted netherite PvP kit (10s cooldown)"), false);
		src.sendFeedback(() -> Text.literal("§e/dock spawn §r— spawn Dock, the fighting bot"), false);
		src.sendFeedback(() -> Text.literal("§e/dock remove §r— remove all Dock bots"), false);
		src.sendFeedback(() -> Text.literal("§e/dock help §r— this list"), false);
		return 1;
	}
}

package com.rudra.pvpkit;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.chat.Component;

/**
 * All commands, registered from {@link DockMod} via Fabric API
 * {@code CommandRegistrationCallback}:
 *
 * <ul>
 *   <li>{@code /dockkit} and {@code /pvpkit} — enchanted netherite PvP kit,
 *       armour auto-equipped (10-second cooldown).</li>
 *   <li>{@code /dock spawn [n]} — spawn 1–50 Dok bots (default 1, staggered 2/tick, spread out).</li>
 *   <li>{@code /dock mode [name]} — PvP mode: mixed, sword, axe, mace, crystal, anchor (no arg = list modes).</li>
 *   <li>{@code /dock list} — list the living bots and where they are.</li>
 *   <li>{@code /dock speed <0.2–0.6>} — bot movement speed (default 0.35).</li>
 *   <li>{@code /dock npc} — place the click-to-spawn NPC at the arena.</li>
 *   <li>{@code /dock remove} — remove every living Dok bot.</li>
 *   <li>{@code /dock arena} — build the big colosseum arena (110x90, protected).</li>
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

	/** Max bots from one /dock spawn command (mass spawn, user-approved 2026-12-08). */
	public static final int MAX_SPAWN = 50;

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(literal("dockkit").executes(safe("give kit", DockCommands::giveKit)));
		dispatcher.register(literal("pvpkit")
				.then(literal("save").executes(safe("save custom kit", DockCommands::saveKit)))
				.then(literal("custom").executes(safe("load custom kit", DockCommands::giveCustomKit)))
				.then(literal("default").executes(safe("give kit", DockCommands::giveKit)))
				.executes(safe("give kit", DockCommands::giveKit)));

		dispatcher.register(literal("dock")
				.then(literal("spawn")
						.then(argument("count", IntegerArgumentType.integer(1, MAX_SPAWN))
								.executes(safe("spawn Dok", DockCommands::spawnBots)))
						.executes(safe("spawn Dok", DockCommands::spawnBot)))
				.then(literal("mode")
						.then(argument("name", StringArgumentType.word())
								.executes(safe("set PvP mode", DockCommands::setMode)))
						.executes(safe("show PvP mode", DockCommands::showMode)))
				.then(literal("remove").executes(safe("remove Dok", DockCommands::removeBots)))
				.then(literal("list").executes(safe("list bots", DockCommands::listBots)))
				.then(literal("speed")
						.then(argument("value", DoubleArgumentType.doubleArg(
										DockBrain.BOT_SPEED_MIN, DockBrain.BOT_SPEED_MAX))
								.executes(safe("set bot speed", DockCommands::setSpeed)))
						.executes(safe("show bot speed", DockCommands::showSpeed)))
				.then(literal("npc").executes(safe("place spawn NPC", DockCommands::placeNpc)))
				.then(literal("arena")
						.then(literal("remove").executes(safe("remove arena", DockCommands::removeArena)))
						.executes(safe("build arena", DockCommands::buildArena)))
				.then(literal("shop").executes(safe("summon shop", DockCommands::summonShop)))
				.then(literal("help").executes(safe("help", DockCommands::help)))
				.executes(safe("help", DockCommands::help)));
	}

	private static ServerPlayer player(CommandContext<CommandSourceStack> ctx) {
		return ctx.getSource().getPlayer();
	}

	/**
	 * Run a command handler so a bug never shows up as Brigadier's generic
	 * "unexpected error": the player gets the real reason in chat and the
	 * full stack trace goes into latest.log.
	 */
	private static Command<CommandSourceStack> safe(String what,
			Command<CommandSourceStack> command) {
		return ctx -> {
			try {
				return command.run(ctx);
			} catch (RuntimeException e) {
				DockMod.LOGGER.error("[PvP BOT] Command {} failed", what, e);
				ctx.getSource().sendFailure(Component.literal("§cPvP BOT: " + what + " failed — "
						+ e.getClass().getSimpleName() + ": " + e.getMessage()
						+ ". Please send latest.log to Rudra!"));
				return 0;
			}
		};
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

	private static int saveKit(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can save a custom kit."));
			return 0;
		}
		if (CustomKit.save(player)) {
			player.sendSystemMessage(Component.literal(
					"§6§lPvP BOT §r§a— custom kit saved! Use /pvpkit custom to load it back."), false);
			return 1;
		}
		ctx.getSource().sendFailure(Component.literal("Could not save your custom kit."));
		return 0;
	}

	private static int giveCustomKit(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can take a custom kit."));
			return 0;
		}
		CustomKit.give(player);
		return 1;
	}

	private static int spawnBot(CommandContext<CommandSourceStack> ctx) {
		return spawnCount(ctx, 1);
	}

	private static int spawnBots(CommandContext<CommandSourceStack> ctx) {
		int count = IntegerArgumentType.getInteger(ctx, "count");
		return spawnCount(ctx, count);
	}

	private static int spawnCount(CommandContext<CommandSourceStack> ctx, int count) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can spawn Dok."));
			return 0;
		}
		// Mass spawn is staggered: bots are queued and created 2 per
		// tick, spread in a ring, so 50 bots never all appear in one tick.
		int queued = DockBot.queueSpawns(player, count);
		if (queued == 0) {
			ctx.getSource().sendFailure(Component.literal("Could not spawn Dok."));
			return 0;
		}
		int queuedFinal = queued;
		ctx.getSource().sendSuccess(
				() -> Component.literal("§6Queued " + queuedFinal + " bot(s) — spawning 2 per tick (first is Dok, the rest get random names)."), false);
		return queued;
	}

	private static int listBots(CommandContext<CommandSourceStack> ctx) {
		java.util.List<String> bots = DockBot.listBots();
		if (bots.isEmpty()) {
			ctx.getSource().sendSuccess(() -> Component.literal("§eNo bots alive. Spawn one with /dock spawn."), false);
			return 1;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("§6§l— Living bots (" + bots.size() + ") —"), false);
		for (String line : bots) {
			String lineFinal = line;
			ctx.getSource().sendSuccess(() -> Component.literal("§e" + lineFinal), false);
		}
		return 1;
	}

	private static int setSpeed(CommandContext<CommandSourceStack> ctx) {
		double value = DoubleArgumentType.getDouble(ctx, "value");
		if (!DockBot.setBotSpeed(value)) {
			ctx.getSource().sendFailure(Component.literal("Speed must be between "
					+ DockBrain.BOT_SPEED_MIN + " and " + DockBrain.BOT_SPEED_MAX + "."));
			return 0;
		}
		ctx.getSource().sendSuccess(() -> Component.literal("§6Bot speed set to " + value + " (default 0.35)."), false);
		return 1;
	}

	private static int showSpeed(CommandContext<CommandSourceStack> ctx) {
		ctx.getSource().sendSuccess(() -> Component.literal("§6Bot speed is " + DockBot.botSpeed() + " (default 0.35, range 0.2–0.6)."), false);
		return 1;
	}

	private static int placeNpc(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can place the spawn NPC."));
			return 0;
		}
		return DockBot.placeNpc(player) ? 1 : 0;
	}

	private static int setMode(CommandContext<CommandSourceStack> ctx) {
		String name = StringArgumentType.getString(ctx, "name");
		DockPvpMode.Mode mode = DockPvpMode.parse(name);
		if (mode == null) {
			ctx.getSource().sendFailure(Component.literal("Unknown PvP mode '" + name
					+ "'. Modes: mixed, sword, axe, mace, crystal, anchor (or /dock mode to list them)."));
			return 0;
		}
		DockBot.setMode(mode);
		ctx.getSource().sendSuccess(() -> Component.literal("§6§lPvP mode: " + DockPvpMode.displayName(mode)
				+ " §r§7— " + DockPvpMode.description(mode)), false);
		if (mode == DockPvpMode.Mode.CRYSTAL || mode == DockPvpMode.Mode.ANCHOR) {
			ctx.getSource().sendSuccess(() -> Component.literal(
					"§eNote: crystal/anchor PvP only works OUTSIDE the protected arena — a blast would crater the arena floor. Inside the arena Dok fights melee instead."), false);
		}
		return 1;
	}

	private static int showMode(CommandContext<CommandSourceStack> ctx) {
		DockPvpMode.Mode current = DockBot.mode();
		ctx.getSource().sendSuccess(() -> Component.literal("§6§l— PvP modes —"), false);
		for (DockPvpMode.Mode mode : DockPvpMode.ALL) {
			DockPvpMode.Mode modeFinal = mode;
			String marker = mode == current ? "§a▶ " : "§7  ";
			ctx.getSource().sendSuccess(() -> Component.literal(marker + DockPvpMode.displayName(modeFinal)
					+ " §r§7— " + DockPvpMode.description(modeFinal)), false);
		}
		ctx.getSource().sendSuccess(() -> Component.literal("§e/dock mode <name> §r— switch the mode (new spawns use it; living bots re-equip)."), false);
		return 1;
	}

	private static int removeBots(CommandContext<CommandSourceStack> ctx) {
		int removed = DockBot.removeAll(ctx.getSource().getServer());
		ctx.getSource().sendSuccess(() -> Component.literal("§6Removed " + removed + " Dok bot(s)."), false);
		return 1;
	}

	private static int buildArena(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can build the arena."));
			return 0;
		}
		DockArena.build(player);
		// The click-to-spawn NPC stands at Dok's side of the arena
		// (redstone marker). No arena, no NPC spot — see DockBot.
		DockBot.placeNpc(player);
		return 1;
	}

	private static int removeArena(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = player(ctx);
		if (player == null) {
			ctx.getSource().sendFailure(Component.literal("Only a player can clear the arena."));
			return 0;
		}
		DockArena.remove(player);
		DockBot.removeNpc(ctx.getSource().getServer());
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
		src.sendSuccess(() -> Component.literal("§6§l— Dok / PvP BOT —"), false);
		src.sendSuccess(() -> Component.literal("§e/dockkit §r(or §e/pvpkit§r) — enchanted netherite PvP kit, armour auto-equipped (10s cooldown)"), false);
		src.sendSuccess(() -> Component.literal("§e/pvpkit save §r— save your current inventory/armour as your custom kit"), false);
		src.sendSuccess(() -> Component.literal("§e/pvpkit custom §r— load your saved custom kit (10s cooldown)"), false);
		src.sendSuccess(() -> Component.literal("§e/pvpkit default §r— back to the standard netherite kit"), false);
		src.sendSuccess(() -> Component.literal("§e/dock spawn [n] §r— spawn 1–50 bots (default 1, staggered 2/tick; first is Dok, the rest get random names)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock mode [name] §r— PvP mode: mixed, sword, axe, mace, crystal, anchor (no arg = list modes)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock list §r— list the living bots"), false);
		src.sendSuccess(() -> Component.literal("§e/dock speed [value] §r— bot speed, 0.2–0.6 (default 0.35)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock npc §r— place the click-to-spawn NPC at the arena (right-click him to spawn a bot)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock remove §r— remove all Dok bots"), false);
		src.sendSuccess(() -> Component.literal("§e/dock arena §r— build the big colosseum arena (110x90, protected)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock arena remove §r— clear the last arena built"), false);
		src.sendSuccess(() -> Component.literal("§e/dock shop §r— summon the shopkeepers (item shop + Diamond Dok, unlimited diamonds)"), false);
		src.sendSuccess(() -> Component.literal("§e/dock help §r— this list"), false);
		return 1;
	}
}

package com.rudra.pvpkit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.entity.TntEntity;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PvP Kit — the mod is called "PvP Kit" (mod id {@code dock}) and its
 * fighting bot is named Dok.
 *
 * <p>Server-side mod: commands and the bot run on the server, so it works
 * in singleplayer (integrated server) and on dedicated servers. It must
 * be installed on the server; clients do not need it.</p>
 */
public class DockMod implements ModInitializer {
	public static final String MOD_ID = "pvpkit";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Last /dockkit use per player (epoch millis), for the cooldown. */
	public static final Map<UUID, Long> KIT_COOLDOWNS = new HashMap<>();

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> DockCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DockBot::onServerTick);
		// Player inventory auto-restore: death snapshots, respawn
		// restore, and the in-arena kit refill (see DockRestore).
		DockRestore.register();
		// Bot persistence: restore the living-bot list shortly after
		// the server starts (DockBot retries if the world is not ready).
		ServerLifecycleEvents.SERVER_STARTED.register(DockBot::scheduleRestore);
		// Click-to-spawn NPC: right-clicking him spawns one bot, and
		// the trade UI never opens (SUCCESS consumes the interaction).
		// Server-side only — a vanilla client needs no mod for this.
		UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (!world.isClient() && DockBot.isSpawnNpc(entity)
					&& player instanceof net.minecraft.server.network.ServerPlayerEntity spawner) {
				DockBot.spawnForClick(spawner);
				return ActionResult.SUCCESS;
			}
			return ActionResult.PASS;
		});
		// Arena protection: nothing inside the arena may be broken —
		// not by mining, not by TNT, not by creepers, not by a mace.
		// Only /dock arena remove can clear it.
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
				!DockArena.isProtected(pos));
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
				DockArena.isProtected(pos) ? ActionResult.FAIL : ActionResult.PASS);
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			net.minecraft.item.ItemStack held = player.getStackInHand(hand);
			if ((held.isOf(Items.TNT) || held.isOf(Items.FLINT_AND_STEEL) || held.isOf(Items.FIRE_CHARGE))
					&& DockArena.isNearProtected(hitResult.getBlockPos(), 2)) {
				return ActionResult.FAIL;
			}
			return ActionResult.PASS;
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (entity instanceof TntEntity || entity instanceof CreeperEntity) {
				if (DockArena.isNearProtected(entity.getBlockPos(), 6)) {
					entity.discard();
				}
			}
		});

		LOGGER.info("[PvP BOT] loaded — /dockkit, /pvpkit, /dock spawn | /dock remove | /dock help");
	}
}

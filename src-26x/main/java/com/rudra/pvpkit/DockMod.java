package com.rudra.pvpkit;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * PvP BOT v2 — the mod is called "PvP Kit" (mod id {@code pvpkit}) and its
 * fighting bot is named Dock (26.x build).
 *
 * <p>Server-side mod: commands and the bot run on the server, so it works
 * in singleplayer (integrated server) and on dedicated servers. It must
 * be installed on the server; clients do not need it.</p>
 */
public class DockMod implements ModInitializer {
	public static final String MOD_ID = "pvpkit";
	public static final String MOD_VERSION = "2.0.0";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Last /dockkit use per player (epoch millis), for the cooldown. */
	public static final Map<UUID, Long> KIT_COOLDOWNS = new HashMap<>();

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> DockCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DockBot::onServerTick);
		LOGGER.info("[PvP BOT] loaded v{} — /dockkit, /pvpkit, /dock spawn [1-5] | /dock remove | /dock arena | /dock shop | /dock help",
				MOD_VERSION);
	}
}

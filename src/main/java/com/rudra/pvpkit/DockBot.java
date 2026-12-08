package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.scoreboard.Scoreboard;
import net.minecraft.scoreboard.Team;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.VillagerData;
import net.minecraft.village.VillagerProfession;
import net.minecraft.village.VillagerType;

/**
 * Dok — the fighting AI bot, v2 (Phase 3 rebuild).
 *
 * <p><b>Dok IS a player now.</b> He is a real {@link ServerPlayerEntity}
 * (a "fake player") with a {@link GameProfile}, registered in the
 * server's player list through a {@link FakeConnection} that drops
 * every packet (the same trick the Carpet mod uses for fake players).
 * Because he is a player entity, he renders with a player model and a
 * real player skin — from the random-skin pool when it has signed
 * entries, otherwise the skin of the player who spawned him.</p>
 *
 * <p><b>Naming (user correction 2026-12-08):</b> exactly ONE bot is
 * named "Dok" — the main one, first spawned — with a shining name
 * (gold scoreboard-team colour + the Glowing outline effect). Every
 * other mass-spawned bot gets a different random name from our own
 * {@link DockNamePool}. The hard guard therefore identifies bots by
 * their STORED UUID + the network handler registered at spawn, never
 * by name alone.</p>
 *
 * <p><b>How he fights (decisions in {@link DockBrain}):</b> nearest
 * target with revenge (last attacker preferred), bow with target
 * leading + melee inside ~10 blocks, crossbow at range, axe to break
 * shields, mace smash, sword/axe jump-crits, shield up when the
 * target winds up a mace, stuck/water/cliff navigation, bunny-hop,
 * retreat + REAL golden-apple eating when hurt, splash potions, real
 * food eating, XP-bottle mending, cobweb offence + escape, ender
 * pearls, totem when nearly dead. Ground fight only — he never flies
 * and never gets an elytra.</p>
 *
 * <p>Side effects to know about: joining the player list makes the
 * server broadcast "Dok joined the game" in chat, and Dok appears in
 * the tab list while he is alive.</p>
 */
public final class DockBot {
	private DockBot() {
	}

	/** The MAIN bot's name. Only one bot at a time is named this. */
	public static final String BOT_NAME = "Dok";
	/** Scoreboard team that makes Dok's name gold (the "shining" name). */
	public static final String DOK_TEAM_NAME = "dok";
	/** Click-to-spawn NPC's nameplate. */
	public static final String NPC_NAME = "Click to spawn Dok";
	/** Max bots alive at once (mass spawn, user-approved 2026-12-08). */
	public static final int MAX_BOTS = 50;
	/** Pending-spawn queue drain rate: bots spawned per server tick. */
	public static final int SPAWNS_PER_TICK = 2;

	/** Hotbar slots for Dok's weapons. */
	private static final int SLOT_SWORD = 0;
	private static final int SLOT_MACE = 1;
	private static final int SLOT_BOW = 2;
	private static final int SLOT_AXE = 3;
	private static final int SLOT_CROSSBOW = 4;

	/** Current bot movement speed (set by /dock speed, default 0.35). */
	private static double botSpeed = KitSpec.BOT_MOVEMENT_SPEED;

	/** Per-bot fight state, keyed by bot UUID. */
	private static final Map<UUID, BotState> BOTS = new HashMap<>();
	/** Click-to-spawn NPC UUIDs (identified by stored UUID, never name). */
	private static final Set<UUID> NPC_UUIDS = new HashSet<>();
	/** Pending mass-spawn queue, drained a few per tick (never all at once). */
	private static final List<PendingSpawn> SPAWN_QUEUE = new ArrayList<>();

	private static final class BotState {
		final ServerPlayerEntity bot;
		/** The network handler registered for this bot at spawn time. */
		final ServerPlayNetworkHandler handler;
		final String name;
		final boolean isMain;
		int strafeDir = 1;
		long lastSmashMs = 0;
		long lastPearlMs = 0;
		long lastHealMs = 0;
		long lastFoodMs = 0;
		long lastPotionMs = 0;
		long lastXpMs = 0;
		long lastCobwebMs = 0;
		long lastCritMs = 0;
		int bowDrawStartTick = -1;
		int lastBowShotTick = -1000;
		int crossbowChargeStartTick = -1;
		boolean smashing = false;
		/** Real-eat state: golden apple / beef being eaten right now. */
		boolean eating = false;
		int eatStartTick = -1;
		Item eatItem = null;
		boolean eatIsHeal = false;
		/** Jump-crit state: tick the crit jump started, or -1. */
		int critJumpTick = -1;
		/** Revenge: last player who hit this bot + when (30 s memory). */
		UUID lastAttackerUuid = null;
		int lastAttackerTick = -100000;
		/** Stuck detection anchor. */
		Vec3d lastPos;
		int lastPosTick = 0;
		int cobwebTicks = 0;
		double lastTargetDist = Double.MAX_VALUE;
		/** Idle wander destination + when it was picked. */
		Vec3d wanderTarget = null;
		int wanderPickTick = -100000;
		/** Spawn anchor for wandering. */
		final Vec3d homePos;

		BotState(ServerPlayerEntity bot, ServerPlayNetworkHandler handler,
				String name, boolean isMain) {
			this.bot = bot;
			this.handler = handler;
			this.name = name;
			this.isMain = isMain;
			this.lastPos = bot.getPos();
			this.homePos = bot.getPos();
		}
	}

	private static final class PendingSpawn {
		final ServerPlayerEntity spawner;
		int remaining;
		int index;

		PendingSpawn(ServerPlayerEntity spawner, int count) {
			this.spawner = spawner;
			this.remaining = count;
			this.index = 0;
		}
	}

	// ---- Speed ---------------------------------------------------------------

	/** Current bot movement speed (default {@link KitSpec#BOT_MOVEMENT_SPEED}). */
	public static double botSpeed() {
		return botSpeed;
	}

	/** Set the bot speed (validated by {@link DockBrain#isValidSpeed}). */
	public static boolean setBotSpeed(double speed) {
		if (!DockBrain.isValidSpeed(speed)) {
			return false;
		}
		botSpeed = speed;
		for (BotState state : BOTS.values()) {
			if (state != null && state.bot != null && state.bot.isAlive()) {
				state.bot.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
						.setBaseValue(speed);
			}
		}
		return true;
	}

	// ---- Spawning ---------------------------------------------------------------

	/** Is the main bot (named "Dok") alive right now? */
	public static boolean isMainAlive() {
		for (BotState state : BOTS.values()) {
			if (state != null && state.isMain && state.bot != null && state.bot.isAlive()) {
				return true;
			}
		}
		return false;
	}

	/** Names of all living bots (for the random-name pool). */
	private static Set<String> livingNames() {
		Set<String> names = new HashSet<>();
		for (BotState state : BOTS.values()) {
			if (state != null && state.bot != null && state.bot.isAlive()) {
				names.add(state.name);
			}
		}
		return names;
	}

	/**
	 * Decide the next bot's name: "Dok" when no main bot is alive,
	 * otherwise a different random name from our own pool.
	 */
	private static String nextBotName(ServerPlayerEntity spawner) {
		if (!isMainAlive()) {
			return BOT_NAME;
		}
		return DockNamePool.randomName(new java.util.Random(spawner.getRandom().nextLong()), livingNames());
	}

	/** Queue {@code count} spawns for staggered creation (2 per tick). */
	public static int queueSpawns(ServerPlayerEntity player, int count) {
		if (count < 1) {
			return 0;
		}
		SPAWN_QUEUE.add(new PendingSpawn(player, count));
		return count;
	}

	/** Spawn one bot next to the player immediately (click-to-spawn path). */
	public static ServerPlayerEntity spawn(ServerPlayerEntity player) {
		String name = nextBotName(player);
		boolean isMain = BOT_NAME.equals(name);
		Vec3d pos = player.getPos();
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		Vec3d at = new Vec3d(pos.x + Math.cos(angle) * 2.5, pos.y, pos.z + Math.sin(angle) * 2.5);
		List<Property> skin = skinProperties(player);
		ServerPlayerEntity bot = spawnBot(player.getServer(), player.getServerWorld(),
				at, player.getYaw(), name, isMain, skin);
		if (bot != null) {
			player.sendMessage(Text.literal("§6§l" + name + " §r§ahas entered the fight! Good luck."), false);
		}
		return bot;
	}

	/** Skin properties for a new bot: random signed pool skin, else spawner's skin. */
	private static List<Property> skinProperties(ServerPlayerEntity spawner) {
		List<Property> out = new ArrayList<>();
		DockSkinPool.SkinEntry entry = DockSkinPool.randomPick(new java.util.Random(spawner.getRandom().nextLong()));
		if (entry != null) {
			out.add(new Property("textures", entry.value(), entry.signature()));
			return out;
		}
		for (Property property : spawner.getGameProfile().getProperties().get("textures")) {
			out.add(property);
		}
		return out;
	}

	/**
	 * Core spawn: build the fake player, register him, place him, kit
	 * him out, shine him if he is the main Dok, and persist the list.
	 * {@code skin} may be empty (default Steve skin, e.g. on restore).
	 */
	private static ServerPlayerEntity spawnBot(MinecraftServer server, ServerWorld world,
			Vec3d at, float yaw, String name, boolean isMain, List<Property> skin) {
		GameProfile profile = new GameProfile(UUID.randomUUID(), name);
		for (Property property : skin) {
			profile.getProperties().put("textures", property);
		}

		ServerPlayerEntity bot = new ServerPlayerEntity(server, world, profile,
				SyncedClientOptions.createDefault());

		// Register him in the player list through a connection that goes
		// nowhere. This is what makes him a visible player entity.
		// (v2.0.1: FakeConnection no longer throws inside onPlayerConnect
		// — see FakeConnection.transitionInbound.)
		FakeConnection connection = new FakeConnection();
		ConnectedClientData clientData = ConnectedClientData.createDefault(profile, false);
		bot.networkHandler = new ServerPlayNetworkHandler(server, connection, bot, clientData);
		server.getPlayerManager().onPlayerConnect(connection, bot, clientData);

		// onPlayerConnect may move a new player to the world spawn, so
		// place Dok next to his challenger afterwards. Teleport (not
		// refreshPositionAndAngles): a proper teleport updates the bot's
		// tracked position and the network handler, so other players
		// actually see him where he is. Same approach as Herobot's
		// BotPlayer.createFake.
		bot.teleport(bot.getServerWorld(), at.x, at.y, at.z, Set.of(), yaw, 0.0f);

		// Stats: 40 hearts, faster, harder hits.
		bot.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(KitSpec.BOT_MAX_HEALTH);
		bot.setHealth(KitSpec.BOT_MAX_HEALTH);
		bot.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED).setBaseValue(botSpeed);
		bot.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE)
				.setBaseValue(KitSpec.BOT_ATTACK_DAMAGE);

		// Same enchanted netherite kit as the player.
		equipKit(bot, world);

		BOTS.put(bot.getUuid(), new BotState(bot, bot.networkHandler, name, isMain));
		if (isMain) {
			shineDok(server, bot);
		}
		saveBots();
		DockMod.LOGGER.info("[Dok] Spawned bot {} (main={})", name, isMain);
		return bot;
	}

	/**
	 * The shining name: gold scoreboard-team colour (renders on a
	 * vanilla client) + the Glowing effect (gold outline). A bold
	 * nameplate is NOT reliably achievable for a player entity via a
	 * team prefix — the prefix is empty-but-bold here, but the honest
	 * guarantee is gold + glowing, not bold.
	 */
	private static void shineDok(MinecraftServer server, ServerPlayerEntity bot) {
		try {
			Scoreboard scoreboard = server.getScoreboard();
			Team team = scoreboard.getTeam(DOK_TEAM_NAME);
			if (team == null) {
				team = scoreboard.addTeam(DOK_TEAM_NAME);
			}
			team.setColor(Formatting.GOLD);
			team.setPrefix(Text.literal("").formatted(Formatting.BOLD));
			scoreboard.addScoreHolderToTeam(bot.getNameForScoreboard(), team);
			bot.addStatusEffect(new StatusEffectInstance(StatusEffects.GLOWING, 1000000, 0, false, false));
		} catch (Exception e) {
			DockMod.LOGGER.warn("[Dok] Could not apply shining name to Dok: {}", e.toString());
		}
	}

	/** Hand Dok the kit: weapons in the hotbar, armour worn, rest in inventory. */
	private static void equipKit(ServerPlayerEntity bot, ServerWorld world) {
		for (ItemStack stack : PvpKit.build(world)) {
			Item item = stack.getItem();
			if (item == Items.NETHERITE_SWORD) {
				bot.getInventory().setStack(SLOT_SWORD, stack);
			} else if (item == Items.MACE) {
				bot.getInventory().setStack(SLOT_MACE, stack);
			} else if (item == Items.BOW) {
				bot.getInventory().setStack(SLOT_BOW, stack);
			} else if (item == Items.NETHERITE_AXE) {
				bot.getInventory().setStack(SLOT_AXE, stack);
			} else if (item == Items.CROSSBOW) {
				bot.getInventory().setStack(SLOT_CROSSBOW, stack);
			} else if (item == Items.NETHERITE_HELMET) {
				bot.equipStack(EquipmentSlot.HEAD, stack);
			} else if (item == Items.NETHERITE_CHESTPLATE) {
				bot.equipStack(EquipmentSlot.CHEST, stack);
			} else if (item == Items.NETHERITE_LEGGINGS) {
				bot.equipStack(EquipmentSlot.LEGS, stack);
			} else if (item == Items.NETHERITE_BOOTS) {
				bot.equipStack(EquipmentSlot.FEET, stack);
			} else if (item == Items.SHIELD) {
				bot.equipStack(EquipmentSlot.OFFHAND, stack);
			} else if (item == Items.ELYTRA) {
				// Dok never flies — the elytra in the kit is for the
				// player only, so the bot does not even carry one.
			} else {
				bot.getInventory().offerOrDrop(stack);
			}
		}
		bot.getInventory().selectedSlot = SLOT_SWORD;
	}

	// ---- Remove / count / list ----------------------------------------------------

	/** Remove every living Dok bot. Returns how many were removed. */
	public static int removeAll(MinecraftServer server) {
		int removed = 0;
		for (UUID uuid : Set.copyOf(BOTS.keySet())) {
			// Use the exact bot object stored at spawn — never look a
			// player up by UUID here (see the HARD GUARD in onServerTick).
			BotState state = BOTS.get(uuid);
			ServerPlayerEntity bot = state == null ? null : state.bot;
			if (bot != null) {
				try {
					server.getPlayerManager().remove(bot);
				} catch (Exception e) {
					DockMod.LOGGER.warn("[Dok] PlayerManager.remove failed, discarding: {}", e.toString());
					bot.discard();
				}
				removed++;
			}
			BOTS.remove(uuid);
		}
		SPAWN_QUEUE.clear();
		saveBots();
		return removed;
	}

	/** Count living Dok bots. */
	public static int count(MinecraftServer server) {
		int n = 0;
		for (BotState state : BOTS.values()) {
			if (state != null && state.bot != null && state.bot.isAlive()) {
				n++;
			}
		}
		return n;
	}

	/** One line per living bot: name, main flag, position. */
	public static List<String> listBots() {
		List<String> out = new ArrayList<>();
		for (BotState state : BOTS.values()) {
			if (state == null || state.bot == null || !state.bot.isAlive()) {
				continue;
			}
			Vec3d pos = state.bot.getPos();
			out.add(state.name + (state.isMain ? " (Dok, main)" : "")
					+ " at " + (int) pos.x + ", " + (int) pos.y + ", " + (int) pos.z);
		}
		return out;
	}

	// ---- Click-to-spawn NPC ----------------------------------------------------------

	/** True when this entity is our click-to-spawn NPC (stored UUID, never name). */
	public static boolean isSpawnNpc(Entity entity) {
		return entity != null && NPC_UUIDS.contains(entity.getUuid());
	}

	/**
	 * Place the click-to-spawn NPC at the arena's redstone marker (Dok's
	 * spawn side). Returns false + chat error when no arena was built —
	 * without an arena there is nowhere defined to put him.
	 */
	public static boolean placeNpc(ServerPlayerEntity player) {
		BlockPos spot = DockArena.dokSpawnSpot();
		if (spot == null) {
			player.sendMessage(Text.literal("§cNo arena built yet — build one with /dock arena first, then the spawn NPC can be placed."), false);
			return false;
		}
		for (UUID uuid : Set.copyOf(NPC_UUIDS)) {
			Entity existing = player.getServerWorld().getEntity(uuid);
			if (existing != null && existing.isAlive()) {
				player.sendMessage(Text.literal("§eThe spawn NPC is already standing at the arena."), false);
				return false;
			}
			NPC_UUIDS.remove(uuid);
		}
		ServerWorld world = player.getServerWorld();
		VillagerEntity npc = new VillagerEntity(net.minecraft.entity.EntityType.VILLAGER, world);
		npc.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		npc.setYaw(player.getYaw());
		npc.setCustomName(Text.literal("§e§l" + NPC_NAME));
		npc.setCustomNameVisible(true);
		npc.setInvulnerable(true);
		npc.setAiDisabled(true);
		npc.setVillagerData(new VillagerData(VillagerType.PLAINS, VillagerProfession.LIBRARIAN, 5));
		world.spawnEntity(npc);
		NPC_UUIDS.add(npc.getUuid());
		player.sendMessage(Text.literal("§6§lDok Arena §r§a— spawn NPC placed at Dok's side (redstone marker). Right-click him to spawn a bot!"), false);
		DockMod.LOGGER.info("[Dok] Placed click-to-spawn NPC at {}", spot);
		return true;
	}

	/** Remove the click-to-spawn NPC (called when the arena is cleared). */
	public static void removeNpc(MinecraftServer server) {
		for (UUID uuid : Set.copyOf(NPC_UUIDS)) {
			for (ServerWorld world : server.getWorlds()) {
				Entity entity = world.getEntity(uuid);
				if (entity != null) {
					entity.discard();
				}
			}
			NPC_UUIDS.remove(uuid);
		}
	}

	/** A player clicked the NPC: spawn one bot (Dok first, else random-named). */
	public static void spawnForClick(ServerPlayerEntity player) {
		if (BOTS.size() + SPAWN_QUEUE.stream().mapToInt(p -> p.remaining).sum() >= MAX_BOTS) {
			player.sendMessage(Text.literal("§cAlready " + MAX_BOTS + " bots — remove some with /dock remove first."), false);
			return;
		}
		ServerPlayerEntity bot = spawn(player);
		if (bot != null) {
			player.sendMessage(Text.literal("§6Spawned " + bot.getGameProfile().getName() + " — fight like a pro!"), false);
		}
	}

	// ---- Persistence -------------------------------------------------------------------

	private static void saveBots() {
		List<DockPersistence.BotRecord> records = new ArrayList<>();
		for (BotState state : BOTS.values()) {
			if (state == null || state.bot == null || !state.bot.isAlive()) {
				continue;
			}
			Vec3d pos = state.bot.getPos();
			String worldId = state.bot.getServerWorld().getRegistryKey().getValue().toString();
			records.add(new DockPersistence.BotRecord(state.name, state.isMain, worldId,
					pos.x, pos.y, pos.z));
		}
		DockPersistence.save(records);
	}

	/** Restore scheduling: set by DockMod on server start, drained in onServerTick. */
	private static boolean restoreScheduled = false;
	private static long restoreAtMs = 0;
	private static int restoreAttempts = 0;

	/** Schedule a delayed bot restore (server just started). */
	public static void scheduleRestore(MinecraftServer server) {
		restoreScheduled = true;
		restoreAtMs = System.currentTimeMillis() + 5000;
		restoreAttempts = 0;
	}

	private static void tryRestore(MinecraftServer server) {
		restoreAttempts++;
		ServerWorld world = server.getOverworld();
		if (world == null) {
			if (restoreAttempts < 5) {
				restoreAtMs = System.currentTimeMillis() + 5000;
				DockMod.LOGGER.info("[Dok] Restore waiting for the overworld (attempt {})", restoreAttempts);
			} else {
				restoreScheduled = false;
				DockMod.LOGGER.warn("[Dok] Restore gave up: overworld never became ready");
			}
			return;
		}
		restoreScheduled = false;
		String overworldId = world.getRegistryKey().getValue().toString();
		List<DockPersistence.BotRecord> records = DockPersistence.load();
		int restored = 0;
		for (DockPersistence.BotRecord record : records) {
			if (!overworldId.equals(record.world())) {
				DockMod.LOGGER.warn("[Dok] Skipping restore of {}: world {} is not loaded",
						record.name(), record.world());
				continue;
			}
			if (livingNames().contains(record.name())) {
				continue;
			}
			List<Property> skin = new ArrayList<>();
			DockSkinPool.SkinEntry entry = DockSkinPool.randomPick(new java.util.Random(world.getRandom().nextLong()));
			if (entry != null) {
				skin.add(new Property("textures", entry.value(), entry.signature()));
			}
			ServerPlayerEntity bot = spawnBot(server, world,
					new Vec3d(record.x(), record.y(), record.z()), 0.0f,
					record.name(), record.main(), skin);
			if (bot != null) {
				restored++;
			}
		}
		DockMod.LOGGER.info("[Dok] Restored {} bot(s) from the last session", restored);
	}

	// ---- Targeting -------------------------------------------------------------------------

	/**
	 * Pick the target: nearest real (non-bot) player within 48 blocks,
	 * preferring the last attacker (revenge, 30 s memory).
	 */
	private static ServerPlayerEntity chooseTarget(ServerPlayerEntity bot,
			BotState state, MinecraftServer server) {
		// Revenge memory: whoever hit Dok last is remembered.
		if (bot.getAttacker() instanceof ServerPlayerEntity attacker
				&& !BOTS.containsKey(attacker.getUuid()) && attacker.isAlive()) {
			state.lastAttackerUuid = attacker.getUuid();
			state.lastAttackerTick = bot.age;
		}
		ServerPlayerEntity best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (ServerPlayerEntity candidate : server.getPlayerManager().getPlayerList()) {
			if (candidate == bot || BOTS.containsKey(candidate.getUuid()) || !candidate.isAlive()) {
				continue;
			}
			double dist = bot.getPos().distanceTo(candidate.getPos());
			if (dist > DockBrain.TARGET_RANGE) {
				continue;
			}
			boolean revenge = candidate.getUuid().equals(state.lastAttackerUuid)
					&& bot.age - state.lastAttackerTick < 600;
			double score = DockBrain.targetScore(dist, revenge);
			if (score > bestScore) {
				bestScore = score;
				best = candidate;
			}
		}
		return best;
	}

	// ---- Inventory helpers -----------------------------------------------------------------

	/** Find a stack of the given item in the bot's inventory, or null. */
	private static ItemStack findStack(ServerPlayerEntity bot, Item item) {
		for (int i = 0; i < bot.getInventory().size(); i++) {
			ItemStack stack = bot.getInventory().getStack(i);
			if (!stack.isEmpty() && stack.isOf(item)) {
				return stack;
			}
		}
		return null;
	}

	/** Hotbar/inventory slot holding the given item, or -1. */
	private static int findSlot(ServerPlayerEntity bot, Item item) {
		for (int i = 0; i < bot.getInventory().size(); i++) {
			ItemStack stack = bot.getInventory().getStack(i);
			if (!stack.isEmpty() && stack.isOf(item)) {
				return i;
			}
		}
		return -1;
	}

	/** Find a splash potion stack of the given potion id, or null. */
	private static ItemStack findSplashPotion(ServerPlayerEntity bot, String potionId) {
		for (int i = 0; i < bot.getInventory().size(); i++) {
			ItemStack stack = bot.getInventory().getStack(i);
			if (stack.isEmpty() || !stack.isOf(Items.SPLASH_POTION)) {
				continue;
			}
			PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
			if (contents == null || contents.potion().isEmpty()) {
				continue;
			}
			Identifier id = Registries.POTION.getId(contents.potion().get().value());
			if (id != null && potionId.equals(id.toString())) {
				return stack;
			}
		}
		return null;
	}

	/** Lowest armour durability fraction across the worn pieces (1.0 = undamaged). */
	private static float lowestArmourDurability(ServerPlayerEntity bot) {
		float lowest = 1.0f;
		for (EquipmentSlot slot : new EquipmentSlot[] {
				EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
			ItemStack stack = bot.getEquippedStack(slot);
			if (stack.isEmpty() || !stack.isDamageable()) {
				continue;
			}
			float fraction = 1.0f - (float) stack.getDamage() / (float) stack.getMaxDamage();
			if (fraction < lowest) {
				lowest = fraction;
			}
		}
		return lowest;
	}

	/** Consume one item from the bot's inventory, if he has one. */
	private static boolean consume(ServerPlayerEntity bot, BotState state, Item item) {
		ItemStack stack = findStack(bot, item);
		if (stack == null) {
			return false;
		}
		stack.decrement(1);
		// Proof of who used what: every item Dok consumes is logged with
		// his name, so in-game testing can show the player never uses
		// anything — only Dok does. See the HARD GUARD in onServerTick.
		DockMod.LOGGER.info("[Dok] {} used {}", state.name, Registries.ITEM.getId(item));
		return true;
	}

	/** Select a hotbar slot as Dok's main hand. */
	private static void selectSlot(ServerPlayerEntity bot, int slot) {
		if (bot.getInventory().selectedSlot != slot) {
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.getInventory().selectedSlot = slot;
		}
	}

	/** Select the inventory slot holding an item (hotbar or not), or false. */
	private static boolean selectItem(ServerPlayerEntity bot, Item item) {
		int slot = findSlot(bot, item);
		if (slot < 0) {
			return false;
		}
		if (slot < 9) {
			selectSlot(bot, slot);
		} else {
			// Not in the hotbar: swap it into the current hotbar slot.
			ItemStack stack = bot.getInventory().getStack(slot);
			ItemStack held = bot.getInventory().getStack(bot.getInventory().selectedSlot);
			bot.getInventory().setStack(slot, held);
			bot.getInventory().setStack(bot.getInventory().selectedSlot, stack);
		}
		return true;
	}

	// ---- Tick -------------------------------------------------------------------------------

	/**
	 * Called every server tick (END_SERVER_TICK). Drains the staggered
	 * spawn queue, restores bots after a restart, and drives every Dok bot:
	 * target, strafe, sprint, weapon, bow, crossbow, mace smash, pearl,
	 * heal, totem, potions, food, cobwebs, XP bottles.
	 *
	 * <p><b>HARD GUARD — 100% of the automation belongs to Dok, 0% to
	 * the player.</b> The AI may ONLY ever act on the exact bot object
	 * created in {@link #spawnBot}. No player-manager lookup by UUID
	 * happens here, so a real player object can never reach
	 * {@link #tickBot}. On top of that, a bot is ticked only if his
	 * UUID is still in {@code BOTS} and his network handler is the one
	 * registered at spawn and points back at him. The profile NAME is
	 * checked only as an extra check for the main Dok bot — random-
	 * named bots are real bots too, and are identified by stored UUID
	 * + handler, never by name. If ANY check fails, the entry is
	 * dropped and the entity is never acted on — the real player is
	 * never made to pearl, wind-charge, eat, shield, or do anything
	 * else automatically, ever.</p>
	 */
	public static void onServerTick(MinecraftServer server) {
		drainSpawnQueue(server);
		if (restoreScheduled && System.currentTimeMillis() >= restoreAtMs) {
			tryRestore(server);
		}
		if (BOTS.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<UUID, BotState>> it = BOTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, BotState> entry = it.next();
			BotState state = entry.getValue();
			ServerPlayerEntity bot = state == null ? null : state.bot;
			boolean nameOk = bot != null && (!state.isMain
					|| BOT_NAME.equals(bot.getGameProfile().getName()));
			if (bot == null || !bot.isAlive()
					|| !entry.getKey().equals(bot.getUuid())
					|| !BOTS.containsKey(bot.getUuid())
					|| !nameOk
					|| state.handler == null || bot.networkHandler != state.handler
					|| bot.networkHandler.player != bot) {
				DockMod.LOGGER.warn("[Dok] HARD GUARD: refusing to tick {} (uuid={}, name={}, handlerOk={}) — not a tracked bot, removing entry",
						bot == null ? "null" : bot.getClass().getSimpleName(),
						bot == null ? entry.getKey() : bot.getUuid(),
						bot == null ? "?" : bot.getGameProfile().getName(),
						bot != null && state != null && bot.networkHandler == state.handler);
				it.remove();
				continue;
			}
			tickBot(bot, state, server, now);
		}
	}

	/** Drain up to SPAWNS_PER_TICK pending spawns, spread in a ring around the spawner. */
	private static void drainSpawnQueue(MinecraftServer server) {
		if (SPAWN_QUEUE.isEmpty()) {
			return;
		}
		int spawnedThisTick = 0;
		Iterator<PendingSpawn> it = SPAWN_QUEUE.iterator();
		while (it.hasNext() && spawnedThisTick < SPAWNS_PER_TICK) {
			PendingSpawn pending = it.next();
			ServerPlayerEntity spawner = pending.spawner;
			if (spawner == null || !spawner.isAlive() || spawner.getServer() == null) {
				it.remove();
				continue;
			}
			if (BOTS.size() >= MAX_BOTS) {
				spawner.sendMessage(Text.literal("§cAlready " + MAX_BOTS + " bots alive — spawn stopped."), false);
				it.remove();
				continue;
			}
			// Spread: golden-angle ring, radius growing with the index
			// so 50 bots do not cram into one spot.
			Vec3d pos = spawner.getPos();
			double angle = pending.index * 2.399963;
			double radius = 2.5 + (pending.index / 6) * 1.5;
			Vec3d at = new Vec3d(pos.x + Math.cos(angle) * radius, pos.y,
					pos.z + Math.sin(angle) * radius);
			String name = nextBotName(spawner);
			boolean isMain = BOT_NAME.equals(name);
			ServerPlayerEntity bot = spawnBot(server, spawner.getServerWorld(),
					at, spawner.getYaw(), name, isMain, skinProperties(spawner));
			if (bot != null) {
				spawnedThisTick++;
			}
			pending.remaining--;
			pending.index++;
			if (pending.remaining <= 0) {
				spawner.sendMessage(Text.literal("§6Spawned bots — fight like a pro! ("
						+ pending.index + " total)"), false);
				it.remove();
			}
		}
	}

	private static void tickBot(ServerPlayerEntity bot, BotState state, MinecraftServer server, long now) {
		ServerPlayerEntity target = chooseTarget(bot, state, server);
		if (target == null) {
			// Nobody to fight: stand down, then wander a little.
			if (state.eating) {
				finishEating(bot, state, now, false);
			}
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.setSprinting(false);
			wander(bot, state);
			return;
		}
		Vec3d botPos = bot.getPos();
		Vec3d targetPos = target.getPos();
		double dist = botPos.distanceTo(targetPos);
		boolean targetFleeing = dist > state.lastTargetDist + 0.02;
		state.lastTargetDist = dist;

		// Aim with bow leading: predict where the target will be when
		// the arrow arrives, and turn smoothly toward that point.
		double lead = DockBrain.leadTicks(dist);
		double[] predicted = DockBrain.predictPosition(
				targetPos.x, target.getEyePos().y, targetPos.z,
				target.getVelocity().x, target.getVelocity().y, target.getVelocity().z, lead);
		aimAt(bot, new Vec3d(predicted[0], predicted[1], predicted[2]));

		boolean targetBlocking = target.isBlocking();
		boolean targetHoldingMace = target.getMainHandStack().isOf(Items.MACE);
		boolean targetFalling = target.getVelocity().y < -0.1;
		boolean targetAbove = target.getY() > bot.getY() + 1.5;
		boolean maceThreat = DockBrain.shouldBlockMace(targetHoldingMace, targetFalling, targetAbove);

		// Off hand: totem when nearly dead, shield otherwise.
		if (DockBrain.shouldHoldTotem(bot.getHealth(), bot.getMaxHealth())) {
			if (!bot.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) && findStack(bot, Items.TOTEM_OF_UNDYING) != null) {
				consume(bot, state, Items.TOTEM_OF_UNDYING);
				bot.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
			}
		} else if (!bot.getOffHandStack().isOf(Items.SHIELD) && findStack(bot, Items.SHIELD) != null) {
			bot.equipStack(EquipmentSlot.OFFHAND, findStack(bot, Items.SHIELD).copy());
		}

		// REAL healing: retreat + really eat a golden apple (eat ticks,
		// then vanilla applies the effects). No more faked instant heal.
		if (!state.eating && !state.smashing
				&& DockBrain.shouldHeal(bot.getHealth(), bot.getMaxHealth(), now, state.lastHealMs)) {
			Item apple = findStack(bot, Items.GOLDEN_APPLE) != null
					? Items.GOLDEN_APPLE : Items.ENCHANTED_GOLDEN_APPLE;
			if (findStack(bot, apple) != null) {
				startEating(bot, state, apple, true);
			}
		}
		// Splash healing when hurt (if not already regenerating).
		if (!state.eating && DockBrain.shouldSplashHeal(bot.getHealth(), bot.getMaxHealth(),
				bot.hasStatusEffect(StatusEffects.REGENERATION), now, state.lastPotionMs)) {
			if (throwSplashPotion(bot, state, "minecraft:strong_healing")) {
				state.lastPotionMs = now;
			}
		}
		// Real food: cooked beef when hungry — never during a mace smash.
		if (!state.eating && !state.smashing
				&& DockBrain.shouldEatFood(bot.getHungerManager().getFoodLevel(),
						state.smashing, now, state.lastFoodMs)) {
			if (findStack(bot, Items.COOKED_BEEF) != null) {
				startEating(bot, state, Items.COOKED_BEEF, false);
			}
		}
		if (state.eating) {
			tickEating(bot, state, now);
		}

		// Auto-potions: strength + swiftness while fighting.
		if (!state.eating && DockBrain.shouldSplashBuff(true,
				bot.hasStatusEffect(StatusEffects.STRENGTH), now, state.lastPotionMs)) {
			if (throwSplashPotion(bot, state, "minecraft:strong_strength")) {
				state.lastPotionMs = now;
			}
		} else if (!state.eating && DockBrain.shouldSplashBuff(true,
				bot.hasStatusEffect(StatusEffects.SPEED), now, state.lastPotionMs)) {
			if (throwSplashPotion(bot, state, "minecraft:strong_swiftness")) {
				state.lastPotionMs = now;
			}
		}
		// Auto-mend: XP bottles when armour is worn down.
		if (DockBrain.shouldThrowXpBottle(lowestArmourDurability(bot), now, state.lastXpMs)) {
			if (throwItem(bot, state, Items.EXPERIENCE_BOTTLE)) {
				state.lastXpMs = now;
			}
		}
		// Cobweb offence: slow a close, fleeing target.
		if (DockBrain.shouldPlaceCobweb(dist, targetFleeing, now, state.lastCobwebMs)) {
			if (placeCobweb(bot, state, target)) {
				state.lastCobwebMs = now;
			}
		}
		// Cobweb escape: break out when stuck in one.
		tickCobwebEscape(bot, state);

		// Gap close: ender pearl when far away.
		if (DockBrain.shouldPearl(dist, now, state.lastPearlMs) && consume(bot, state, Items.ENDER_PEARL)) {
			Vec3d to = targetPos.subtract(botPos).normalize();
			double x = targetPos.x - to.x * 3.0;
			double z = targetPos.z - to.z * 3.0;
			bot.teleport(bot.getServerWorld(), x, targetPos.y + 0.5, z, Set.of(), bot.getYaw(), 0.0f);
			state.lastPearlMs = now;
			DockMod.LOGGER.info("[Dok] {} pearled to his target", state.name);
		}

		// Weapon choice (scored by situation).
		boolean smashReady = now - state.lastSmashMs >= DockBrain.SMASH_COOLDOWN_MS;
		boolean crossbowCharged = bot.getMainHandStack().isOf(Items.CROSSBOW)
				&& net.minecraft.item.CrossbowItem.isCharged(bot.getMainHandStack());
		DockBrain.Weapon weapon = DockBrain.chooseWeapon(dist, smashReady, targetBlocking, crossbowCharged);

		if (state.eating) {
			// Eating: retreat from the target, no attacking, no bow.
			moveBot(bot, state, target, dist, true);
			return;
		}

		if (weapon == DockBrain.Weapon.BOW) {
			selectSlot(bot, SLOT_BOW);
			// Draw the bow, release at full draw.
			if (state.bowDrawStartTick < 0) {
				bot.setCurrentHand(Hand.MAIN_HAND);
				state.bowDrawStartTick = bot.age;
			} else if (bot.age - state.bowDrawStartTick >= DockBrain.BOW_DRAW_TICKS
					&& bot.age - state.lastBowShotTick >= DockBrain.BOW_SHOT_COOLDOWN_TICKS) {
				bot.stopUsingItem();
				state.lastBowShotTick = bot.age;
				state.bowDrawStartTick = -1;
			}
		} else if (weapon == DockBrain.Weapon.CROSSBOW) {
			selectSlot(bot, SLOT_CROSSBOW);
			if (crossbowCharged) {
				// Charged: release to fire.
				bot.stopUsingItem();
				state.crossbowChargeStartTick = -1;
			} else if (!bot.isUsingItem()) {
				bot.setCurrentHand(Hand.MAIN_HAND);
				state.crossbowChargeStartTick = bot.age;
			} else if (state.crossbowChargeStartTick >= 0
					&& bot.age - state.crossbowChargeStartTick > DockBrain.CROSSBOW_CHARGE_TICKS + 10) {
				// Safety: never charge forever if the item state desyncs.
				bot.stopUsingItem();
				state.crossbowChargeStartTick = -1;
			}
		} else {
			if (state.bowDrawStartTick >= 0) {
				bot.stopUsingItem();
				state.bowDrawStartTick = -1;
			}
			if (state.crossbowChargeStartTick >= 0) {
				bot.stopUsingItem();
				state.crossbowChargeStartTick = -1;
			}
			// Mace smash: jump on a wind charge, hit on the way down.
			if (DockBrain.shouldSmash(dist, bot.isOnGround(), now, state.lastSmashMs)
					&& consume(bot, state, Items.WIND_CHARGE)) {
				selectSlot(bot, SLOT_MACE);
				bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.9, bot.getVelocity().z));
				state.smashing = true;
				state.lastSmashMs = now;
			}
			if (state.smashing) {
				selectSlot(bot, SLOT_MACE);
				if (!bot.isOnGround() && bot.getVelocity().y < 0.0 && dist <= DockBrain.SMASH_HIT_RANGE) {
					attack(bot, state, target);
					state.smashing = false;
				} else if (bot.isOnGround() && bot.getVelocity().y <= 0.0) {
					state.smashing = false;
				}
			} else if (weapon == DockBrain.Weapon.AXE) {
				// Shield-break: axe vs a blocking target (40% commit
				// chance — otherwise flank with the sword instead).
				if (DockBrain.shouldShieldBreak(bot.getRandom().nextDouble())) {
					selectSlot(bot, SLOT_AXE);
					if (dist <= DockBrain.MELEE_RANGE) {
						attack(bot, state, target);
					}
				} else {
					selectSlot(bot, SLOT_SWORD);
					if (dist <= DockBrain.MELEE_RANGE) {
						attack(bot, state, target);
					}
				}
			} else {
				// Sword (or axe as a melee alternative): jump-crits.
				selectSlot(bot, SLOT_SWORD);
				if (state.critJumpTick < 0
						&& DockBrain.shouldJumpCrit(dist, bot.isOnGround(), now, state.lastCritMs)) {
					bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
					state.critJumpTick = bot.age;
				} else if (state.critJumpTick >= 0
						&& DockBrain.jumpCritWindowOpen(bot.age - state.critJumpTick,
								bot.getVelocity().y < 0.0)
						&& dist <= DockBrain.MELEE_RANGE) {
					attack(bot, state, target);
					state.lastCritMs = now;
					state.critJumpTick = -1;
				} else if (state.critJumpTick >= 0
						&& bot.age - state.critJumpTick > DockBrain.JUMP_CRIT_WINDOW_TICKS) {
					state.critJumpTick = -1;
					if (dist <= DockBrain.MELEE_RANGE) {
						attack(bot, state, target);
					}
				} else if (dist <= DockBrain.MELEE_RANGE && state.critJumpTick < 0) {
					attack(bot, state, target);
				}
			}
			// Shield up between swings, when the target is close — or
			// when the target is winding up a mace smash at any range.
			if ((dist < 4.0 || maceThreat) && !state.smashing
					&& bot.getAttackCooldownProgress(0.5f) < 0.8f
					&& bot.getOffHandStack().isOf(Items.SHIELD) && !bot.isUsingItem()) {
				bot.setCurrentHand(Hand.OFF_HAND);
			} else if (bot.isUsingItem() && bot.getActiveItem().isOf(Items.SHIELD)
					&& (dist >= 4.0 && !maceThreat || bot.getAttackCooldownProgress(0.5f) >= 0.8f)) {
				bot.stopUsingItem();
			}
		}

		// Movement: strafe around the target, close the gap, sprint when far.
		moveBot(bot, state, target, dist, false);
	}

	// ---- Real eating --------------------------------------------------------------------------

	/** Start a REAL eat action: select the food, raise it, eat ticks run on the server. */
	private static void startEating(ServerPlayerEntity bot, BotState state, Item food, boolean isHeal) {
		if (!selectItem(bot, food)) {
			return;
		}
		bot.setCurrentHand(Hand.MAIN_HAND);
		state.eating = true;
		state.eatStartTick = bot.age;
		state.eatItem = food;
		state.eatIsHeal = isHeal;
		DockMod.LOGGER.info("[Dok] {} started eating {}", state.name, Registries.ITEM.getId(food));
	}

	/** Advance an in-progress eat; vanilla finishes it after EAT_TICKS. */
	private static void tickEating(ServerPlayerEntity bot, BotState state, long now) {
		if (!bot.isUsingItem()) {
			// Vanilla finished the eat (item consumed, effects applied).
			finishEating(bot, state, now, true);
			return;
		}
		if (bot.age - state.eatStartTick >= DockBrain.EAT_TICKS + DockBrain.EAT_FALLBACK_GRACE_TICKS) {
			// FALLBACK (honest): fake players do not always get their
			// use-ticks progressed by the server, so the eat never
			// finishes on its own. Force it: stop, consume one, apply
			// the food's effects ourselves. Logged, not silent.
			bot.stopUsingItem();
			if (consume(bot, state, state.eatItem)) {
				if (state.eatIsHeal) {
					boolean enchanted = state.eatItem == Items.ENCHANTED_GOLDEN_APPLE;
					bot.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION,
							enchanted ? 400 : 100, 1));
					bot.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 0));
					if (enchanted) {
						bot.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 6000, 0));
						bot.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 6000, 0));
					}
					bot.heal(4.0f);
				} else {
					bot.getHungerManager().add(8, 0.8f);
				}
			}
			DockMod.LOGGER.info("[Dok] {} real-eat fallback applied for {} (vanilla use-tick did not finish)",
					state.name, Registries.ITEM.getId(state.eatItem));
			finishEating(bot, state, now, true);
		}
	}

	private static void finishEating(ServerPlayerEntity bot, BotState state, long now, boolean finished) {
		if (finished && state.eatIsHeal) {
			state.lastHealMs = now;
		} else if (finished) {
			state.lastFoodMs = now;
		}
		state.eating = false;
		state.eatStartTick = -1;
		state.eatItem = null;
	}

	// ---- Throwables / cobwebs ----------------------------------------------------------------------

	/** Throw a splash potion at Dok's own feet (self-buff / self-heal). */
	private static boolean throwSplashPotion(ServerPlayerEntity bot, BotState state, String potionId) {
		ItemStack stack = findSplashPotion(bot, potionId);
		if (stack == null) {
			return false;
		}
		if (!selectItem(bot, Items.SPLASH_POTION)) {
			return false;
		}
		// Throw it: the use() call on the held stack creates the thrown
		// potion entity and consumes one from the stack (vanilla rules).
		bot.getMainHandStack().use(bot.getServerWorld(), bot, Hand.MAIN_HAND);
		DockMod.LOGGER.info("[Dok] {} threw splash {}", state.name, potionId);
		return true;
	}

	/** Throw a throwable item (XP bottle) from the bot's hand. */
	private static boolean throwItem(ServerPlayerEntity bot, BotState state, Item item) {
		if (!selectItem(bot, item)) {
			return false;
		}
		bot.getMainHandStack().use(bot.getServerWorld(), bot, Hand.MAIN_HAND);
		DockMod.LOGGER.info("[Dok] {} threw {}", state.name, Registries.ITEM.getId(item));
		return true;
	}

	/** Place a cobweb at the target's feet to slow a fleeing target. */
	private static boolean placeCobweb(ServerPlayerEntity bot, BotState state, ServerPlayerEntity target) {
		if (findStack(bot, Items.COBWEB) == null) {
			return false;
		}
		BlockPos at = target.getBlockPos();
		ServerWorld world = bot.getServerWorld();
		if (!world.getBlockState(at).isAir()) {
			return false;
		}
		if (world.setBlockState(at, net.minecraft.block.Blocks.COBWEB.getDefaultState())) {
			consume(bot, state, Items.COBWEB);
			DockMod.LOGGER.info("[Dok] {} webbed {}", state.name, target.getName().getString());
			return true;
		}
		return false;
	}

	/** Escape routine when Dok is stuck inside a cobweb. */
	private static void tickCobwebEscape(ServerPlayerEntity bot, BotState state) {
		ServerWorld world = bot.getServerWorld();
		boolean inCobweb = world.getBlockState(bot.getBlockPos()).isOf(net.minecraft.block.Blocks.COBWEB);
		if (!inCobweb) {
			state.cobwebTicks = 0;
			return;
		}
		state.cobwebTicks++;
		if (DockBrain.shouldEscapeCobweb(true, state.cobwebTicks)) {
			// Break the web under him, then jump clear.
			world.setBlockState(bot.getBlockPos(), net.minecraft.block.Blocks.AIR.getDefaultState());
			bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.5, bot.getVelocity().z));
			state.cobwebTicks = 0;
			DockMod.LOGGER.info("[Dok] {} broke out of a cobweb", state.name);
		}
	}

	// ---- Combat helpers ----------------------------------------------------------------------------

	/** One melee swing, gated on the attack cooldown (miss/mistake rolls apply). */
	private static void attack(ServerPlayerEntity bot, BotState state, PlayerEntity target) {
		if (bot.isUsingItem()) {
			bot.stopUsingItem();
		}
		if (bot.getAttackCooldownProgress(0.5f) < 0.9f) {
			return;
		}
		if (DockBrain.shouldMiss(bot.getRandom().nextDouble())) {
			return;
		}
		if (DockBrain.shouldMistake(bot.getRandom().nextDouble())) {
			return;
		}
		bot.attack(target);
		bot.resetLastAttackedTicks();
	}

	/** Smooth aim: turn toward the predicted eye position, at most 25°/tick. */
	private static void aimAt(ServerPlayerEntity bot, Vec3d eyePos) {
		Vec3d from = bot.getEyePos();
		double dx = eyePos.x - from.x;
		double dy = eyePos.y - from.y;
		double dz = eyePos.z - from.z;
		double targetYaw = DockBrain.yawTo(from.x, from.z, eyePos.x, eyePos.z);
		double newYaw = DockBrain.turnYaw(bot.getYaw(), targetYaw, DockBrain.TURN_MAX_STEP_DEGREES);
		bot.setYaw((float) newYaw);
		bot.setHeadYaw((float) newYaw);
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double pitch = -Math.toDegrees(Math.atan2(dy, horizontal));
		bot.setPitch((float) pitch);
	}

	/** Idle wander: drift to a random point within ~10 blocks of home. */
	private static void wander(ServerPlayerEntity bot, BotState state) {
		if (state.wanderTarget == null
				|| DockBrain.shouldPickWanderTarget(bot.age - state.wanderPickTick)) {
			double angle = bot.getRandom().nextDouble() * Math.PI * 2;
			double radius = bot.getRandom().nextDouble() * DockBrain.WANDER_RADIUS;
			Vec3d home = state.homePos;
			state.wanderTarget = new Vec3d(home.x + Math.cos(angle) * radius, home.y,
					home.z + Math.sin(angle) * radius);
			state.wanderPickTick = bot.age;
		}
		Vec3d to = state.wanderTarget.subtract(bot.getPos());
		to = new Vec3d(to.x, 0.0, to.z);
		if (to.lengthSquared() < 0.25) {
			return;
		}
		Vec3d forward = to.normalize();
		aimAt(bot, new Vec3d(state.wanderTarget.x, bot.getEyePos().y, state.wanderTarget.z));
		bot.move(MovementType.SELF, forward.multiply(0.12));
		if (bot.horizontalCollision && bot.isOnGround()) {
			bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
		}
	}

	/** Strafe + approach movement, applied with a collision-aware move. */
	private static void moveBot(ServerPlayerEntity bot, BotState state,
			ServerPlayerEntity target, double dist, boolean retreating) {
		Vec3d to = target.getPos().subtract(bot.getPos());
		to = new Vec3d(to.x, 0.0, to.z);
		if (to.lengthSquared() < 0.0001) {
			return;
		}
		Vec3d forward = to.normalize();
		// Perpendicular strafe direction, flipping every so often.
		Vec3d strafe = new Vec3d(-forward.z, 0.0, forward.x).multiply(state.strafeDir);
		if (bot.age % DockBrain.STRAFE_FLIP_TICKS == 0) {
			state.strafeDir = DockBrain.strafeDirection(bot.age);
		}
		double forwardAmount = retreating ? -1.0
				: (dist > 2.5 ? 1.0 : (dist < DockBrain.TOO_CLOSE_RANGE ? -0.6 : 0.0));
		boolean sprint = !retreating && DockBrain.shouldSprint(dist);
		bot.setSprinting(sprint);
		double speed = sprint ? 0.28 : 0.20; // blocks per tick
		Vec3d delta = forward.multiply(forwardAmount * speed).add(strafe.multiply(0.6 * speed));
		bot.move(MovementType.SELF, delta);

		// Water: swim up and keep moving instead of sinking.
		if (DockBrain.shouldSwimUp(bot.isTouchingWater())) {
			bot.setVelocity(new Vec3d(bot.getVelocity().x,
					Math.max(bot.getVelocity().y, 0.4), bot.getVelocity().z));
		}
		// Bunny-hop: jump while sprinting on the ground — never mid-smash.
		if (DockBrain.shouldBunnyHop(sprint, bot.isOnGround(), state.smashing)) {
			bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
		}
		// Stuck detection: barely moved while trying to move → jump and
		// strafe the other way instead of pushing into the wall forever.
		if (bot.age - state.lastPosTick >= DockBrain.STUCK_TICKS) {
			double moved = bot.getPos().distanceTo(state.lastPos);
			if (DockBrain.isStuck(moved, DockBrain.STUCK_TICKS) && !state.smashing) {
				state.strafeDir = -state.strafeDir;
				bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
				DockMod.LOGGER.info("[Dok] {} stuck — flipping strafe and jumping", state.name);
			}
			state.lastPos = bot.getPos();
			state.lastPosTick = bot.age;
		}
		// Wall jump (kept from before): if a wall blocks the way, jump
		// it instead of pushing into it forever. Never during a smash.
		if (bot.horizontalCollision && bot.isOnGround() && !state.smashing) {
			bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
		}
	}
}

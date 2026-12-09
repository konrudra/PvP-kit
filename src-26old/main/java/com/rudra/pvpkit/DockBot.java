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
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.PlayerTeam;

/**
 * Dok — the fighting AI bot, v2 (Phase 3 rebuild).
 *
 * <p><b>Dok IS a player now.</b> He is a real {@link ServerPlayer}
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
 * target winds up a mace, stuck/water/cliff navigation (no
 * bunny-hop — removed fix round 3, it kept him hovering),
 * retreat + REAL golden-apple eating when hurt, splash potions as a
 * top-up only (Strength II, Speed II and Fire Resistance are
 * pre-applied at spawn and refreshed before expiry — fix round 3),
 * real food eating, XP-bottle mending, cobweb escape only (he NEVER
 * places cobwebs — removed fix round 3), real
 * thrown ender pearls (never a direct teleport in combat), totem when
 * nearly dead. Ground fight only — he never flies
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
		final ServerPlayer bot;
		/** The network handler registered for this bot at spawn time. */
		final ServerGamePacketListenerImpl handler;
		final String name;
		final boolean isMain;
		int strafeDir = 1;
		long lastSmashMs = 0;
		long lastPearlMs = 0;
		/** Once-per-life regeneration used yet? A fresh BotState is
		 * created on every spawn, so this resets every life — the
		 * bot regenerates at most once per life (fix round 3: the
		 * user said Dok never dies, "bahut regeneration ho raha
		 * hai"). Regeneration I, 15 seconds, level I only. */
		boolean regenUsed = false;
		long lastFoodMs = 0;
		long lastPotionMs = 0;
		long lastXpMs = 0;
		/** Tick of the last automatic jump (wall / stuck recovery) —
		 * rate-limited so Dok cannot hop every tick (float fix). */
		int lastAutoJumpTick = -100000;
		/** Last millis a crystal/anchor arena warning was chatted. */
		long lastArenaWarnMs = 0;
		long lastCritMs = 0;
		int bowDrawStartTick = -1;
		int lastBowShotTick = -1000;
		int crossbowChargeStartTick = -1;
		boolean smashing = false;
		/** Tick the current mace smash started (timeout guard, see below). */
		int smashStartTick = -1;
		/** Real-eat state: cooked beef being eaten right now, for
		 * hunger only — bots NEVER eat to heal anymore (fix round 3).
		 * The only healing a bot ever gets is its once-per-life
		 * regeneration (see regenUsed above). */
		boolean eating = false;
		int eatStartTick = -1;
		Item eatItem = null;
		/** Jump-crit state: tick the crit jump started, or -1. */
		int critJumpTick = -1;
		/** Revenge: last player who hit this bot + when (30 s memory). */
		UUID lastAttackerUuid = null;
		int lastAttackerTick = -100000;
		/** Last tick the target's attack cooldown was seen dropping (he swung). */
		int lastTargetSwingTick = -100000;
		/** Target's attack cooldown progress last tick (to spot a swing). */
		float lastTargetCd = 1.0f;
		/** Stuck detection anchor. */
		Vec3 lastPos;
		int lastPosTick = 0;
		int cobwebTicks = 0;
		double lastTargetDist = Double.MAX_VALUE;
		/** PvP mode the bot was last equipped for (null = not yet). */
		DockPvpMode.Mode modeApplied = null;
		/** Human reaction: UUID of the target being fought right now. */
		UUID currentTargetUuid = null;
		/** Tick until which the bot is still reacting to a NEW target
		 * (no first swing yet — 2–5 ticks, 100–250 ms). */
		int reactionUntilTick = -1;
		/** Time-boxed strafe: ticks left in the current strafe burst
		 * (8–18), then the direction flips or the bot runs straight. */
		int strafeTicksLeft = 0;
		/** Straight-run pause between strafe bursts, ticks left. */
		int strafePauseTicksLeft = 0;
		/** W-tap: ticks sprint stays released after landing a hit. */
		int wtapTicksLeft = 0;
		/** Crystal PvP: 0 idle, 1 obsidian placed, 2 crystal placed. */
		int crystalStep = 0;
		BlockPos crystalObsidianPos = null;
		long lastCrystalMs = 0;
		int crystalFails = 0;
		/** Anchor PvP: 0 idle, 1 anchor placed, 2 charged. */
		int anchorStep = 0;
		BlockPos anchorPos = null;
		long lastAnchorMs = 0;
		int anchorFails = 0;
		/** Idle wander destination + when it was picked. */
		Vec3 wanderTarget = null;
		int wanderPickTick = -100000;
		/** Spawn anchor for wandering. */
		final Vec3 homePos;

		BotState(ServerPlayer bot, ServerGamePacketListenerImpl handler,
				String name, boolean isMain) {
			this.bot = bot;
			this.handler = handler;
			this.name = name;
			this.isMain = isMain;
			this.lastPos = bot.position();
			this.homePos = bot.position();
		}
	}

	private static AttributeInstance attribute(ServerPlayer bot,
			net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
		AttributeInstance instance = bot.getAttribute(attribute);
		if (instance == null) {
			throw new IllegalStateException("Dok is missing attribute: " + attribute);
		}
		return instance;
	}

	private static final class PendingSpawn {
		final ServerPlayer spawner;
		int remaining;
		int index;

		PendingSpawn(ServerPlayer spawner, int count) {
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

	/** Current PvP mode for all bots (set by {@code /dock mode}). */
	private static DockPvpMode.Mode CURRENT_MODE = DockPvpMode.DEFAULT;

	/** Current PvP mode. */
	public static DockPvpMode.Mode mode() {
		return CURRENT_MODE;
	}

	/**
	 * Switch the PvP mode for all bots. New spawns get the mode's kit
	 * at spawn; living bots re-equip for the new mode on their next
	 * tick (see {@link #tickBot}).
	 */
	public static void setMode(DockPvpMode.Mode mode) {
		CURRENT_MODE = mode;
		for (BotState state : BOTS.values()) {
			state.modeApplied = null;
		}
		DockMod.LOGGER.info("[Dok] PvP mode set to {}", DockPvpMode.displayName(mode));
	}

	/** Set the bot speed (validated by {@link DockBrain#isValidSpeed}). */
	public static boolean setBotSpeed(double speed) {
		if (!DockBrain.isValidSpeed(speed)) {
			return false;
		}
		botSpeed = speed;
		for (BotState state : BOTS.values()) {
			if (state != null && state.bot != null && state.bot.isAlive()) {
				attribute(state.bot, Attributes.MOVEMENT_SPEED)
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
	private static String nextBotName(ServerPlayer spawner) {
		if (!isMainAlive()) {
			return BOT_NAME;
		}
		return DockNamePool.randomName(new java.util.Random(spawner.getRandom().nextLong()), livingNames());
	}

	/** Queue {@code count} spawns for staggered creation (2 per tick). */
	public static int queueSpawns(ServerPlayer player, int count) {
		if (count < 1) {
			return 0;
		}
		SPAWN_QUEUE.add(new PendingSpawn(player, count));
		return count;
	}

	/** Spawn one bot next to the player immediately (click-to-spawn path). */
	public static ServerPlayer spawn(ServerPlayer player) {
		String name = nextBotName(player);
		boolean isMain = BOT_NAME.equals(name);
		Vec3 pos = player.position();
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		Vec3 at = new Vec3(pos.x + Math.cos(angle) * 2.5, pos.y, pos.z + Math.sin(angle) * 2.5);
		List<Property> skin = skinProperties(player);
		ServerPlayer bot = spawnBot(player.level().getServer(), player.level(),
				at, player.getYRot(), name, isMain, skin);
		if (bot != null) {
			player.sendSystemMessage(Component.literal("§6§l" + name + " §r§ahas entered the fight! Good luck."), false);
		}
		return bot;
	}

	/** Skin properties for a new bot: random signed pool skin, else spawner's skin. */
	private static List<Property> skinProperties(ServerPlayer spawner) {
		List<Property> out = new ArrayList<>();
		DockSkinPool.SkinEntry entry = DockSkinPool.randomPick(new java.util.Random(spawner.getRandom().nextLong()));
		if (entry != null) {
			out.add(new Property("textures", entry.value(), entry.signature()));
			return out;
		}
		for (Property property : spawner.getGameProfile().properties().get("textures")) {
			out.add(property);
		}
		return out;
	}

	/**
	 * Core spawn: build the fake player, register him, place him, kit
	 * him out, shine him if he is the main Dok, and persist the list.
	 * {@code skin} may be empty (default Steve skin, e.g. on restore).
	 */
	private static ServerPlayer spawnBot(MinecraftServer server, ServerLevel world,
			Vec3 at, float yaw, String name, boolean isMain, List<Property> skin) {
		GameProfile profile = new GameProfile(UUID.randomUUID(), name);
		for (Property property : skin) {
			profile.properties().put("textures", property);
		}

		ServerPlayer bot = new ServerPlayer(server, world, profile,
				ClientInformation.createDefault());

		// Register him in the player list through a connection that goes
		// nowhere. This is what makes him a visible player entity.
		// (v2.0.1: FakeConnection no longer throws inside onPlayerConnect
		// — see FakeConnection.transitionInbound.)
		FakeConnection connection = new FakeConnection();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		bot.connection = new ServerGamePacketListenerImpl(server, connection, bot, cookie);
		server.getPlayerList().placeNewPlayer(connection, bot, cookie);

		// onPlayerConnect may move a new player to the world spawn, so
		// place Dok next to his challenger afterwards. Teleport (not
		// refreshPositionAndAngles): a proper teleport updates the bot's
		// tracked position and the network handler, so other players
		// actually see him where he is. Same approach as Herobot's
		// BotPlayer.createFake.
		bot.teleportTo(bot.level(), at.x, at.y, at.z, Set.of(), yaw, 0.0f, false);

		// Stats: 10 hearts (normal player health), faster, harder hits.
		attribute(bot, Attributes.MAX_HEALTH).setBaseValue(KitSpec.BOT_MAX_HEALTH);
		bot.setHealth(KitSpec.BOT_MAX_HEALTH);
		attribute(bot, Attributes.MOVEMENT_SPEED).setBaseValue(botSpeed);
		attribute(bot, Attributes.ATTACK_DAMAGE)
				.setBaseValue(KitSpec.BOT_ATTACK_DAMAGE);

		// Same enchanted netherite kit as the player, plus the current
		// PvP mode's extras (obsidian/crystals, anchors/glowstone).
		equipKit(bot, world);
		equipModeExtras(bot, CURRENT_MODE);

		// POTIONS PRE-APPLIED (fix round 3, user request): Dok spawns
		// with his buffs already on — Strength II, Speed II and Fire
		// Resistance, before his first tick — so he never starts a
		// fight unbuffed while a splash potion is still being thrown.
		// refreshBuffs() in tickBot keeps them up from then on.
		applySpawnBuffs(bot);

		BotState state = new BotState(bot, bot.connection, name, isMain);
		state.modeApplied = CURRENT_MODE;
		state.regenUsed = false; // fresh life: once-per-life regeneration available
		BOTS.put(bot.getUUID(), state);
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
	private static void shineDok(MinecraftServer server, ServerPlayer bot) {
		try {
			Scoreboard scoreboard = server.getScoreboard();
			PlayerTeam team = scoreboard.getPlayerTeam(DOK_TEAM_NAME);
			if (team == null) {
				team = new PlayerTeam(scoreboard, DOK_TEAM_NAME);
			}
			team.setColor(ChatFormatting.GOLD);
			team.setPlayerPrefix(Component.literal("").withStyle(ChatFormatting.BOLD));
			scoreboard.addPlayerToTeam(bot.getScoreboardName(), team);
			bot.addEffect(new MobEffectInstance(MobEffects.GLOWING, 1000000, 0, false, false));
		} catch (Exception e) {
			DockMod.LOGGER.warn("[Dok] Could not apply shining name to Dok: {}", e.toString());
		}
	}

	/** Hand Dok the kit: weapons in the hotbar, armour worn, rest in inventory.
	 * Dok's kit is {@link PvpKit#buildBot} — the player kit MINUS
	 * cobwebs (fix round 3: Dok must never place a cobweb) and with
	 * NO firework and NO elytra (he never flies). */
	private static void equipKit(ServerPlayer bot, ServerLevel world) {
		for (ItemStack stack : PvpKit.buildBot(world)) {
			Item item = stack.getItem();
			if (item == Items.NETHERITE_SWORD) {
				bot.getInventory().setItem(SLOT_SWORD, stack);
			} else if (item == Items.MACE) {
				bot.getInventory().setItem(SLOT_MACE, stack);
			} else if (item == Items.BOW) {
				bot.getInventory().setItem(SLOT_BOW, stack);
			} else if (item == Items.NETHERITE_AXE) {
				bot.getInventory().setItem(SLOT_AXE, stack);
			} else if (item == Items.CROSSBOW) {
				bot.getInventory().setItem(SLOT_CROSSBOW, stack);
			} else if (item == Items.NETHERITE_HELMET) {
				bot.setItemSlot(EquipmentSlot.HEAD, stack);
			} else if (item == Items.NETHERITE_CHESTPLATE) {
				bot.setItemSlot(EquipmentSlot.CHEST, stack);
			} else if (item == Items.NETHERITE_LEGGINGS) {
				bot.setItemSlot(EquipmentSlot.LEGS, stack);
			} else if (item == Items.NETHERITE_BOOTS) {
				bot.setItemSlot(EquipmentSlot.FEET, stack);
			} else if (item == Items.SHIELD) {
				bot.setItemSlot(EquipmentSlot.OFFHAND, stack);
			} else if (item == Items.ELYTRA) {
				// Dok never flies — the elytra in the kit is for the
				// player only, so the bot does not even carry one.
			} else {
				// NEVER-DROP: insertStack only — if the bot's
				// inventory is somehow full (he picked items up),
				// the stack is simply not given, never dropped.
				bot.getInventory().add(stack);
			}
		}
		bot.getInventory().setSelectedSlot(SLOT_SWORD);
	}

	/** Hand the bot the current PvP mode's extra kit (obsidian/crystals, anchors/glowstone). */
	private static void equipModeExtras(ServerPlayer bot, DockPvpMode.Mode mode) {
		for (KitSpec.Entry entry : KitSpec.MODE_KIT_EXTRAS.getOrDefault(mode, List.of())) {
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.itemId()));
			if (item != Items.AIR) {
				// NEVER-DROP: insertStack only (see equipKit).
				bot.getInventory().add(new ItemStack(item, entry.count()));
			}
		}
	}

	/**
	 * POTIONS PRE-APPLIED (fix round 3): give Dok his fight buffs at
	 * spawn, before his first tick — Strength II + Speed II (the
	 * kit's splash potions, applied directly instead of thrown) and
	 * Fire Resistance (the user asked for it by name; the kit's
	 * enchanted golden apple gives the same effect). Particles are
	 * shown, so the player can SEE the buffs are on from the first
	 * second. Regeneration / Absorption / Resistance are NOT standing
	 * buffs — and Regeneration is NOT from eating anymore either:
	 * bots never eat to heal; they get Regeneration I for 15 seconds
	 * exactly once per life (see tickBot). Player buffs are
	 * untouched: this is Dok-only, by the user's instruction.
	 */
	private static void applySpawnBuffs(ServerPlayer bot) {
		bot.addEffect(new MobEffectInstance(MobEffects.STRENGTH,
				DockBrain.BUFF_DURATION_STRENGTH_TICKS, DockBrain.BUFF_STRENGTH_AMPLIFIER,
				false, true));
		bot.addEffect(new MobEffectInstance(MobEffects.SPEED,
				DockBrain.BUFF_DURATION_SPEED_TICKS, DockBrain.BUFF_SPEED_AMPLIFIER,
				false, true));
		bot.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,
				DockBrain.BUFF_DURATION_FIRE_RESISTANCE_TICKS,
				DockBrain.BUFF_FIRE_RESISTANCE_AMPLIFIER, false, true));
		DockMod.LOGGER.info("[Dok] {} spawned with buffs: Strength II, Speed II, Fire Resistance",
				bot.getGameProfile().name());
	}

	/**
	 * Keep the pre-applied buffs up: every tick, re-apply any buff
	 * that is missing or has fewer than 30 s left
	 * ({@link DockBrain#shouldRefreshBuff}), well before it lapses
	 * mid-fight. Runs whether or not Dok has a target, so the buffs
	 * never lapse while he is idle either. Vanilla replaces the old
	 * instance when the new one has the same amplifier and a longer
	 * remaining duration, so re-applying is a refresh, not a stack.
	 */
	private static void refreshBuffs(ServerPlayer bot, BotState state) {
		boolean refreshed = false;
		refreshed |= refreshOneBuff(bot, MobEffects.STRENGTH,
				DockBrain.BUFF_DURATION_STRENGTH_TICKS, DockBrain.BUFF_STRENGTH_AMPLIFIER);
		refreshed |= refreshOneBuff(bot, MobEffects.SPEED,
				DockBrain.BUFF_DURATION_SPEED_TICKS, DockBrain.BUFF_SPEED_AMPLIFIER);
		refreshed |= refreshOneBuff(bot, MobEffects.FIRE_RESISTANCE,
				DockBrain.BUFF_DURATION_FIRE_RESISTANCE_TICKS,
				DockBrain.BUFF_FIRE_RESISTANCE_AMPLIFIER);
		if (refreshed) {
			DockMod.LOGGER.info("[Dok] {} refreshed his fight buffs", state.name);
		}
	}

	/** Re-apply one buff if it is missing or nearly expired. */
	private static boolean refreshOneBuff(ServerPlayer bot,
			Holder<MobEffect> effect, int durationTicks, int amplifier) {
		MobEffectInstance current = bot.getEffect(effect);
		int remaining = current == null ? -1 : current.getDuration();
		if (!DockBrain.shouldRefreshBuff(remaining)) {
			return false;
		}
		bot.addEffect(new MobEffectInstance(effect, durationTicks, amplifier, false, true));
		return true;
	}

	/**
	 * Move one item from the bot's inventory into his off hand, and
	 * put the old off-hand stack back into the inventory slot it came
	 * from. A real move — nothing is ever duplicated or destroyed.
	 * (The old code copied the shield every tick it was missing, and
	 * the totem swap destroyed whatever the totem displaced.)
	 */
	private static void swapToOffhand(ServerPlayer bot, Item item) {
		int slot = findSlot(bot, item);
		if (slot < 0) {
			return;
		}
		ItemStack moving = bot.getInventory().removeItem(slot, 1);
		ItemStack oldOffhand = bot.getOffhandItem();
		bot.setItemSlot(EquipmentSlot.OFFHAND, moving);
		if (!oldOffhand.isEmpty()) {
			bot.getInventory().setItem(slot, oldOffhand);
		}
	}

	// ---- Remove / count / list ----------------------------------------------------

	/** Remove every living Dok bot. Returns how many were removed. */
	public static int removeAll(MinecraftServer server) {
		int removed = 0;
		for (UUID uuid : Set.copyOf(BOTS.keySet())) {
			// Use the exact bot object stored at spawn — never look a
			// player up by UUID here (see the HARD GUARD in onServerTick).
			BotState state = BOTS.get(uuid);
			ServerPlayer bot = state == null ? null : state.bot;
			if (bot != null) {
				try {
					server.getPlayerList().remove(bot);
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

	/**
	 * NEVER-DROP (fix round 3): discard every item entity within 2
	 * blocks of a bot that just died in the fight. A bot is a player,
	 * so vanilla drops his whole kit where he fell — 50 mass-spawned
	 * bots dying would litter the arena with hundreds of items and
	 * lag the game, exactly what the user complained about. Death
	 * drops scatter ~1–2 blocks, so a 2-block box around the corpse
	 * catches them the same tick the death is noticed (END_SERVER_TICK,
	 * after the world's death handling already spawned them). Edge
	 * case, accepted: if the real player died within 2 blocks of Dok
	 * at the same moment, his drops there go too — but the player has
	 * the auto-restore (DockRestore), so nothing is lost for good.
	 */
	private static void discardBotDeathDrops(ServerPlayer bot) {
		ServerLevel world = bot.level();
		AABB box = bot.getBoundingBox().inflate(2.0);
		int discarded = 0;
		for (ItemEntity drop : world.getEntitiesOfClass(ItemEntity.class, box, e -> true)) {
			drop.discard();
			discarded++;
		}
		if (discarded > 0) {
			DockMod.LOGGER.info("[Dok] Discarded {} death drop(s) from dead bot {}",
					discarded, bot.getGameProfile().name());
		}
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

	/** True when this UUID is one of our tracked bots (a real player is never a bot). */
	public static boolean isBot(UUID uuid) {
		return BOTS.containsKey(uuid);
	}

	/** One line per living bot: name, main flag, position. */
	public static List<String> listBots() {
		List<String> out = new ArrayList<>();
		for (BotState state : BOTS.values()) {
			if (state == null || state.bot == null || !state.bot.isAlive()) {
				continue;
			}
			Vec3 pos = state.bot.position();
			out.add(state.name + (state.isMain ? " (Dok, main)" : "")
					+ " at " + (int) pos.x + ", " + (int) pos.y + ", " + (int) pos.z);
		}
		return out;
	}

	// ---- Click-to-spawn NPC ----------------------------------------------------------

	/** True when this entity is our click-to-spawn NPC (stored UUID, never name). */
	public static boolean isSpawnNpc(Entity entity) {
		return entity != null && NPC_UUIDS.contains(entity.getUUID());
	}

	/**
	 * Place the click-to-spawn NPC at the arena's redstone marker (Dok's
	 * spawn side). Returns false + chat error when no arena was built —
	 * without an arena there is nowhere defined to put him.
	 */
	public static boolean placeNpc(ServerPlayer player) {
		BlockPos spot = DockArena.dokSpawnSpot();
		if (spot == null) {
			player.sendSystemMessage(Component.literal("§cNo arena built yet — build one with /dock arena first, then the spawn NPC can be placed."), false);
			return false;
		}
		for (UUID uuid : Set.copyOf(NPC_UUIDS)) {
			Entity existing = player.level().getEntity(uuid);
			if (existing != null && existing.isAlive()) {
				player.sendSystemMessage(Component.literal("§eThe spawn NPC is already standing at the arena."), false);
				return false;
			}
			NPC_UUIDS.remove(uuid);
		}
		ServerLevel world = player.level();
		EntityType<Villager> type = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE
				.getValue(Identifier.parse("minecraft:villager"));
		Villager npc = new Villager(type, world);
		npc.setPos(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
		npc.setYRot(player.getYRot());
		npc.setCustomName(Component.literal("§e§l" + NPC_NAME));
		npc.setCustomNameVisible(true);
		npc.setInvulnerable(true);
		npc.setNoAi(true);
		npc.setVillagerData(new VillagerData(
				BuiltInRegistries.VILLAGER_TYPE.get(Identifier.parse("minecraft:plains")).orElseThrow(),
				BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.parse("minecraft:librarian")).orElseThrow(),
				5));
		world.addFreshEntity(npc);
		NPC_UUIDS.add(npc.getUUID());
		player.sendSystemMessage(Component.literal("§6§lDok Arena §r§a— spawn NPC placed at Dok's side (redstone marker). Right-click him to spawn a bot!"), false);
		DockMod.LOGGER.info("[Dok] Placed click-to-spawn NPC at {}", spot);
		return true;
	}

	/** Remove the click-to-spawn NPC (called when the arena is cleared). */
	public static void removeNpc(MinecraftServer server) {
		for (UUID uuid : Set.copyOf(NPC_UUIDS)) {
			for (ServerLevel world : server.getAllLevels()) {
				Entity entity = world.getEntity(uuid);
				if (entity != null) {
					entity.discard();
				}
			}
			NPC_UUIDS.remove(uuid);
		}
	}

	/** A player clicked the NPC: spawn one bot (Dok first, else random-named). */
	public static void spawnForClick(ServerPlayer player) {
		if (BOTS.size() + SPAWN_QUEUE.stream().mapToInt(p -> p.remaining).sum() >= MAX_BOTS) {
			player.sendSystemMessage(Component.literal("§cAlready " + MAX_BOTS + " bots — remove some with /dock remove first."), false);
			return;
		}
		ServerPlayer bot = spawn(player);
		if (bot != null) {
			player.sendSystemMessage(Component.literal("§6Spawned " + bot.getGameProfile().name() + " — fight like a pro!"), false);
		}
	}

	// ---- Persistence -------------------------------------------------------------------

	private static void saveBots() {
		List<DockPersistence.BotRecord> records = new ArrayList<>();
		for (BotState state : BOTS.values()) {
			if (state == null || state.bot == null || !state.bot.isAlive()) {
				continue;
			}
			Vec3 pos = state.bot.position();
			String worldId = state.bot.level().dimension().identifier().toString();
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
		ServerLevel world = server.overworld();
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
		String overworldId = world.dimension().identifier().toString();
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
			ServerPlayer bot = spawnBot(server, world,
					new Vec3(record.x(), record.y(), record.z()), 0.0f,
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
	private static ServerPlayer chooseTarget(ServerPlayer bot,
			BotState state, MinecraftServer server) {
		// Revenge memory: whoever hit Dok last is remembered.
		if (bot.getLastAttacker() instanceof ServerPlayer attacker
				&& !BOTS.containsKey(attacker.getUUID()) && attacker.isAlive()) {
			state.lastAttackerUuid = attacker.getUUID();
			state.lastAttackerTick = bot.tickCount;
		}
		ServerPlayer best = null;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (ServerPlayer candidate : server.getPlayerList().getPlayers()) {
			if (candidate == bot || BOTS.containsKey(candidate.getUUID()) || !candidate.isAlive()) {
				continue;
			}
			double dist = bot.position().distanceTo(candidate.position());
			if (dist > DockBrain.TARGET_RANGE) {
				continue;
			}
			boolean revenge = candidate.getUUID().equals(state.lastAttackerUuid)
					&& bot.tickCount - state.lastAttackerTick < 600;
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
	private static ItemStack findStack(ServerPlayer bot, Item item) {
		for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
			ItemStack stack = bot.getInventory().getItem(i);
			if (!stack.isEmpty() && stack.is(item)) {
				return stack;
			}
		}
		return null;
	}

	/** Hotbar/inventory slot holding the given item, or -1. */
	private static int findSlot(ServerPlayer bot, Item item) {
		for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
			ItemStack stack = bot.getInventory().getItem(i);
			if (!stack.isEmpty() && stack.is(item)) {
				return i;
			}
		}
		return -1;
	}

	/** Find a splash potion stack of the given potion id, or null. */
	private static ItemStack findSplashPotion(ServerPlayer bot, String potionId) {
		for (int i = 0; i < bot.getInventory().getContainerSize(); i++) {
			ItemStack stack = bot.getInventory().getItem(i);
			if (stack.isEmpty() || !stack.is(Items.SPLASH_POTION)) {
				continue;
			}
			PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
			if (contents == null || contents.potion().isEmpty()) {
				continue;
			}
			Identifier id = BuiltInRegistries.POTION.getKey(contents.potion().get().value());
			if (id != null && potionId.equals(id.toString())) {
				return stack;
			}
		}
		return null;
	}

	/** Lowest armour durability fraction across the worn pieces (1.0 = undamaged). */
	private static float lowestArmourDurability(ServerPlayer bot) {
		float lowest = 1.0f;
		for (EquipmentSlot slot : new EquipmentSlot[] {
				EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
			ItemStack stack = bot.getItemBySlot(slot);
			if (stack.isEmpty() || !stack.isDamageableItem()) {
				continue;
			}
			float fraction = 1.0f - (float) stack.getDamageValue() / (float) stack.getMaxDamage();
			if (fraction < lowest) {
				lowest = fraction;
			}
		}
		return lowest;
	}

	/** Consume one item from the bot's inventory, if he has one. */
	private static boolean consume(ServerPlayer bot, BotState state, Item item) {
		ItemStack stack = findStack(bot, item);
		if (stack == null) {
			return false;
		}
		stack.shrink(1);
		// Proof of who used what: every item Dok consumes is logged with
		// his name, so in-game testing can show the player never uses
		// anything — only Dok does. See the HARD GUARD in onServerTick.
		DockMod.LOGGER.info("[Dok] {} used {}", state.name, BuiltInRegistries.ITEM.getKey(item));
		return true;
	}

	/** Select a hotbar slot as Dok's main hand. */
	private static void selectSlot(ServerPlayer bot, int slot) {
		if (bot.getInventory().getSelectedSlot() != slot) {
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.getInventory().setSelectedSlot(slot);
		}
	}

	/** Select the inventory slot holding an item (hotbar or not), or false. */
	private static boolean selectItem(ServerPlayer bot, Item item) {
		int slot = findSlot(bot, item);
		if (slot < 0) {
			return false;
		}
		if (slot < 9) {
			selectSlot(bot, slot);
		} else {
			// Not in the hotbar: swap it into the current hotbar slot.
			ItemStack stack = bot.getInventory().getItem(slot);
			ItemStack held = bot.getInventory().getItem(bot.getInventory().getSelectedSlot());
			bot.getInventory().setItem(slot, held);
			bot.getInventory().setItem(bot.getInventory().getSelectedSlot(), stack);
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
			ServerPlayer bot = state == null ? null : state.bot;
			boolean nameOk = bot != null && (!state.isMain
					|| BOT_NAME.equals(bot.getGameProfile().name()));
			if (bot == null || !bot.isAlive()
					|| !entry.getKey().equals(bot.getUUID())
					|| !BOTS.containsKey(bot.getUUID())
					|| !nameOk
					|| state.handler == null || bot.connection != state.handler
					|| bot.connection.player != bot) {
				// NEVER-DROP (fix round 3): a bot that died in the
				// fight drops his whole kit on the ground (bots are
				// players) — that litter is the same lag the user
				// complained about with player drops. Discard his
				// death drops instantly, before the entry goes away.
				// (Bots removed by /dock remove never die, so they
				// never drop — this branch only fires on a real death.)
				if (bot != null && !bot.isAlive()) {
					discardBotDeathDrops(bot);
				}
				DockMod.LOGGER.warn("[Dok] HARD GUARD: refusing to tick {} (uuid={}, name={}, handlerOk={}) — not a tracked bot, removing entry",
						bot == null ? "null" : bot.getClass().getSimpleName(),
						bot == null ? entry.getKey() : bot.getUUID(),
						bot == null ? "?" : bot.getGameProfile().name(),
						bot != null && state != null && bot.connection == state.handler);
				it.remove();
				continue;
			}
			// FIX (circling bug, root cause #1 — proven by bytecode):
			// a fake player's Player.tick() NEVER runs on its
			// own, because the server only ticks playerTick() via the
			// network handler, and Dok's FakeConnection has no channel
			// (ServerNetworkIo skips channel-less connections). Without
			// it, lastAttackedTicks stays 0 forever, so the attack
			// cooldown sits at ~0.04 and attack() never fires; item
			// use timers freeze (the bow never fires, the crossbow
			// never charges); velocity is never integrated (every jump
			// is a no-op); hunger never drains. Calling playerTick()
			// once per tick per bot restores all of it. Do NOT call
			// connection.tick() instead — it does position sync
			// plus a floating-kick check a fake player would trip.
			// playerTick() may send a health/food update packet when
			// those change; FakeConnection drops it, so it is harmless.
			bot.doTick();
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
			ServerPlayer spawner = pending.spawner;
			if (spawner == null || !spawner.isAlive() || spawner.level().getServer() == null) {
				it.remove();
				continue;
			}
			if (BOTS.size() >= MAX_BOTS) {
				spawner.sendSystemMessage(Component.literal("§cAlready " + MAX_BOTS + " bots alive — spawn stopped."), false);
				it.remove();
				continue;
			}
			// Spread: golden-angle ring, radius growing with the index
			// so 50 bots do not cram into one spot.
			Vec3 pos = spawner.position();
			double angle = pending.index * 2.399963;
			double radius = 2.5 + (pending.index / 6) * 1.5;
			Vec3 at = new Vec3(pos.x + Math.cos(angle) * radius, pos.y,
					pos.z + Math.sin(angle) * radius);
			String name = nextBotName(spawner);
			boolean isMain = BOT_NAME.equals(name);
			ServerPlayer bot = spawnBot(server, spawner.level(),
					at, spawner.getYRot(), name, isMain, skinProperties(spawner));
			if (bot != null) {
				spawnedThisTick++;
			}
			pending.remaining--;
			pending.index++;
			if (pending.remaining <= 0) {
				spawner.sendSystemMessage(Component.literal("§6Spawned bots — fight like a pro! ("
						+ pending.index + " total)"), false);
				it.remove();
			}
		}
	}

	private static void tickBot(ServerPlayer bot, BotState state, MinecraftServer server, long now) {
		// Keep the pre-applied fight buffs up (Strength II, Speed II,
		// Fire Resistance) — re-applied well before expiry, whether
		// or not Dok has a target right now.
		refreshBuffs(bot, state);
		ServerPlayer target = chooseTarget(bot, state, server);
		if (target == null) {
			// Nobody to fight: stand down, then wander a little.
			// Clear the target so the next fight starts with a fresh
			// human reaction delay.
			state.currentTargetUuid = null;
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
		// NEW TARGET = HUMAN REACTION TIME. A real player needs
		// 100–250 ms to notice a new target before his first swing,
		// so Dok waits 2–5 ticks after acquiring (or switching)
		// targets. He still walks and turns during the window — he
		// just does not swing yet. tryAttack enforces it.
		if (!target.getUUID().equals(state.currentTargetUuid)) {
			state.currentTargetUuid = target.getUUID();
			state.reactionUntilTick = bot.tickCount
					+ DockBrain.reactionDelayTicks(bot.getRandom().nextInt(4));
		}
		boolean reacting = bot.tickCount < state.reactionUntilTick;
		Vec3 botPos = bot.position();
		Vec3 targetPos = target.position();
		double dist = botPos.distanceTo(targetPos);
		state.lastTargetDist = dist;

		// Aim with bow leading: predict where the target will be when
		// the arrow arrives, and turn smoothly toward that point.
		double lead = DockBrain.leadTicks(dist);
		double[] predicted = DockBrain.predictPosition(
				targetPos.x, target.getEyePosition().y, targetPos.z,
				target.getDeltaMovement().x, target.getDeltaMovement().y, target.getDeltaMovement().z, lead);
		aimAt(bot, new Vec3(predicted[0], predicted[1], predicted[2]));

		boolean targetBlocking = target.isBlocking();
		boolean targetHoldingMace = target.getMainHandItem().is(Items.MACE);
		boolean targetFalling = target.getDeltaMovement().y < -0.1;
		boolean targetAbove = target.getY() > bot.getY() + 1.5;
		boolean maceThreat = DockBrain.shouldBlockMace(targetHoldingMace, targetFalling, targetAbove);

		// Spot the target's swings: his attack cooldown drops sharply
		// right after he swings. A swing in the last ~2 seconds means
		// another one is coming — that's when the shield goes up
		// (timed blocking, not just "he is close").
		float targetCd = target.getAttackStrengthScale(0.5f);
		if (targetCd < state.lastTargetCd - 0.2f) {
			state.lastTargetSwingTick = bot.tickCount;
		}
		state.lastTargetCd = targetCd;
		boolean targetAttackReady = bot.tickCount - state.lastTargetSwingTick <= 40 && targetCd >= 0.6f;

		// Mode re-equip: if /dock mode changed since this bot was
		// equipped, hand him the new mode's extras now.
		if (state.modeApplied != CURRENT_MODE) {
			equipModeExtras(bot, CURRENT_MODE);
			state.modeApplied = CURRENT_MODE;
		}

		// Off hand: totem when hurt, shield otherwise. The swap is a
		// real move (see swapToOffhand) — nothing is duplicated or
		// destroyed. The totem threshold is 40% HP now (8 HP at the
		// normal 20 HP): a totem must be in the off hand BEFORE the
		// killing blow lands. While eating Dok is vulnerable, so the
		// totem stays ready then too.
		boolean totemNow = DockBrain.shouldHoldTotem(bot.getHealth(), bot.getMaxHealth())
				|| state.eating;
		if (totemNow) {
			if (!bot.getOffhandItem().is(Items.TOTEM_OF_UNDYING)) {
				swapToOffhand(bot, Items.TOTEM_OF_UNDYING);
			}
		} else if (!bot.getOffhandItem().is(Items.SHIELD)) {
			swapToOffhand(bot, Items.SHIELD);
		}

		// ONCE-PER-LIFE REGENERATION (fix round 3 — the user said Dok
		// never dies, "bahut regeneration ho raha hai"): a bot may
		// regenerate exactly ONCE in its life — Regeneration I for
		// 15 seconds (300 ticks), then never again until he respawns.
		// No golden-apple eating to heal, no splash-healing loop, no
		// running away to heal: he fights on and dies like a normal
		// player when the damage keeps coming. A sword must be able
		// to kill him; he must not die in 1-2 hits either (20 HP).
		if (!state.regenUsed
				&& DockBrain.shouldRegenOnce(bot.getHealth(), bot.getMaxHealth())) {
			bot.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
					DockBrain.REGEN_ONCE_DURATION_TICKS, 0));
			state.regenUsed = true;
			DockMod.LOGGER.info("[Dok] {} used his once-per-life regeneration", state.name);
		}
		// Real food: cooked beef when hungry — never during a mace smash.
		if (!state.eating && !state.smashing
				&& DockBrain.shouldEatFood(bot.getFoodData().getFoodLevel(),
						state.smashing, now, state.lastFoodMs)) {
			if (findStack(bot, Items.COOKED_BEEF) != null) {
				startEating(bot, state, Items.COOKED_BEEF);
			}
		}
		if (state.eating) {
			tickEating(bot, state, now);
		}

		// Auto-potions: strength + swiftness while fighting.
		if (!state.eating && DockBrain.shouldSplashBuff(true,
				bot.hasEffect(MobEffects.STRENGTH), now, state.lastPotionMs)) {
			if (throwSplashPotion(bot, state, "minecraft:strong_strength")) {
				state.lastPotionMs = now;
			}
		} else if (!state.eating && DockBrain.shouldSplashBuff(true,
				bot.hasEffect(MobEffects.SPEED), now, state.lastPotionMs)) {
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
		// Cobweb escape only: break out when stuck in one. Dok NEVER
		// places cobwebs anymore (fix round 3 — the user said he
		// places them again and again); this only removes a web
		// someone else put on him.
		tickCobwebEscape(bot, state);

		// Gap close: THROW a real ender pearl when far away.
		//
		// FIX ROUND 3 (user's #1 complaint — "main maar raha toh mere
		// peeche turant teleport ho raha hai"): the old code called
		// bot.teleportTo() directly to 3 blocks from the target, so the
		// instant Dok was hit at range he appeared behind the player.
		// Now he throws a real pearl like a player does (see
		// throwPearlAt): it flies, it can be dodged, and vanilla only
		// teleports him when it LANDS. Never teleport directly during
		// combat — the only teleport left in this file is the initial
		// spawn placement in spawnBot. Not while eating or mid-smash:
		// a real player cannot throw while his hand is busy.
		if (!state.eating && !state.smashing
				&& DockBrain.shouldPearl(dist, now, state.lastPearlMs)
				&& throwPearlAt(bot, state, target, dist)) {
			state.lastPearlMs = now;
		}

		// Weapon choice for the current PvP mode.
		boolean smashReady = now - state.lastSmashMs >= DockBrain.SMASH_COOLDOWN_MS;
		boolean crossbowCharged = bot.getMainHandItem().is(Items.CROSSBOW)
				&& net.minecraft.world.item.CrossbowItem.isCharged(bot.getMainHandItem());
		DockBrain.Weapon weapon = DockBrain.chooseWeaponForMode(CURRENT_MODE, dist,
				smashReady, targetBlocking, crossbowCharged);

		if (state.eating) {
			// Eating (cooked beef, hunger only — never to heal): keep
			// closing, no attacking, no bow — and NEVER retreat.
			// Bots do not run away to heal (fix round 3).
			moveBot(bot, state, target, dist, false);
			return;
		}

		// Crystal / anchor PvP: a state machine that places, then
		// detonates from a safe distance. While it runs, normal melee
		// pauses (the bot is positioning for the blast) — the state
		// machine moves the bot itself. Crystal and anchor only ever
		// run OUTSIDE the protected arena (and 8 blocks clear of it):
		// a blast would crater the arena floor, so inside or near
		// the arena these return false and the bot fights melee
		// instead (with a chat warning, throttled).
		if (tickCrystal(bot, state, target, dist, now)
				|| tickAnchor(bot, state, target, dist, now)) {
			return;
		}

		if (weapon == DockBrain.Weapon.BOW) {
			// Select by ITEM, not by fixed hotbar slot: selectItem
			// (potions, food) swaps items around, so a fixed slot may
			// no longer hold the bow. Item selection always finds it.
			selectItem(bot, Items.BOW);
			// Draw the bow, release at full draw. No draw before the
			// reaction window ends — a real player does not start
			// drawing the instant a new target appears.
			if (state.bowDrawStartTick < 0 && !reacting) {
				bot.startUsingItem(InteractionHand.MAIN_HAND);
				state.bowDrawStartTick = bot.tickCount;
			} else if (bot.tickCount - state.bowDrawStartTick >= DockBrain.BOW_DRAW_TICKS
					&& bot.tickCount - state.lastBowShotTick >= DockBrain.BOW_SHOT_COOLDOWN_TICKS) {
				bot.stopUsingItem();
				state.lastBowShotTick = bot.tickCount;
				state.bowDrawStartTick = -1;
			}
		} else if (weapon == DockBrain.Weapon.CROSSBOW) {
			selectItem(bot, Items.CROSSBOW);
			if (crossbowCharged) {
				// Charged: release to fire.
				bot.stopUsingItem();
				state.crossbowChargeStartTick = -1;
			} else if (!bot.isUsingItem() && !reacting) {
				bot.startUsingItem(InteractionHand.MAIN_HAND);
				state.crossbowChargeStartTick = bot.tickCount;
			} else if (state.crossbowChargeStartTick >= 0
					&& bot.tickCount - state.crossbowChargeStartTick > DockBrain.CROSSBOW_CHARGE_TICKS + 10) {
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
			// Not during the reaction window — a smash is a committed
			// move a real player does not start before he has reacted.
			// The jump is a NORMAL vanilla-height jump (0.42, ~1.25
			// blocks — fix round 3: the old 0.9 wind-charge leap was
			// ~5 blocks high, "iska jump itna hai").
			if (!reacting && DockBrain.shouldSmash(dist, bot.onGround(), now, state.lastSmashMs)
					&& consume(bot, state, Items.WIND_CHARGE)) {
				selectItem(bot, Items.MACE);
				bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, DockBrain.JUMP_VELOCITY, bot.getDeltaMovement().z));
				state.smashing = true;
				state.smashStartTick = bot.tickCount;
				state.lastSmashMs = now;
			}
			if (state.smashing) {
				selectItem(bot, Items.MACE);
				if (bot.tickCount - state.smashStartTick > 25) {
					// Belt-and-braces timeout: a wind-charge jump
					// lasts ~22 ticks, so a smash still running after
					// 25 ticks is stuck (velocity never integrated —
					// see the playerTick fix above). Without this the
					// bot would skip every other attack forever.
					state.smashing = false;
					DockMod.LOGGER.info("[Dok] {} smash timed out, clearing", state.name);
				} else if (!bot.onGround() && bot.getDeltaMovement().y < 0.0 && dist <= DockBrain.SMASH_HIT_RANGE) {
					// The smash hit BYPASSES the vanilla attack-
					// cooldown gate (see smashHit): the mace's
					// cooldown is ~33 ticks but the jump only falls
					// for ~11, so the gated attack() could never
					// fire before Dok landed.
					smashHit(bot, state, target);
					state.smashing = false;
				} else if (bot.onGround() && bot.getDeltaMovement().y <= 0.0) {
					state.smashing = false;
				}
			} else {
				// Melee, attack FIRST.
				//
				// FIX (circling bug): the old code let the crit-jump
				// state machine own the attack — the bot only swung
				// inside a 2-tick fall window, or after that window
				// expired, and a missed window still burned the crit
				// cooldown. Between those moments the bot just kept
				// strafing around the player without ever swinging.
				// Now the plain attack fires whenever the target is in
				// range and the cooldown is ready, every tick; the
				// jump-crit is only a bonus on top, never a
				// replacement for the attack.
				if (weapon == DockBrain.Weapon.AXE) {
					// Hold the axe STEADILY (fix round 3, R3): the old
					// code rolled the 40% shield-break chance every
					// tick whether or not the target was blocking, so
					// in axe mode the held weapon flipped sword<->axe
					// on ~48% of ticks — and every switch zeroed the
					// attack cooldown, so the axe effectively never
					// landed a hit. The axe is held whenever the axe
					// is the chosen weapon, blocking or not.
					selectItem(bot, Items.NETHERITE_AXE);
				} else if (weapon == DockBrain.Weapon.MACE) {
					// Hold the MACE (fix round 3, R1 companion): the
					// old code held the sword here, so in mace mode
					// the mace only appeared for a fraction of a
					// second mid-smash — mace mode looked exactly
					// like sword mode. Between smashes the bot now
					// swings the mace on the ground like a real
					// mace player; the smash itself is the bonus.
					selectItem(bot, Items.MACE);
				} else {
					selectItem(bot, Items.NETHERITE_SWORD);
				}
				boolean swung = tryAttack(bot, state, target, dist);
				// Jump-crit: a bonus, never a gate. Only jump when
				// we did NOT swing this tick, so the jump never eats
				// an attack — and only count the crit cooldown when
				// a crit actually lands.
				if (!swung && state.critJumpTick < 0
						&& DockBrain.shouldJumpCrit(dist, bot.onGround(), now, state.lastCritMs)) {
					// Vanilla-height jump (0.42, ~1.25 blocks) — a
					// jump-crit is a normal player jump, not a leap.
					bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, DockBrain.JUMP_VELOCITY, bot.getDeltaMovement().z));
					state.critJumpTick = bot.tickCount;
				} else if (state.critJumpTick >= 0) {
					if (DockBrain.jumpCritWindowOpen(bot.tickCount - state.critJumpTick,
							bot.getDeltaMovement().y < 0.0)) {
						if (tryAttack(bot, state, target, dist)) {
							state.lastCritMs = now;
						}
						state.critJumpTick = -1;
					} else if (bot.tickCount - state.critJumpTick > DockBrain.JUMP_CRIT_WINDOW_TICKS) {
						state.critJumpTick = -1;
					}
				}
			}
			// Shield: timed blocking — raise when the target is about
			// to hit (he swung recently and his cooldown is nearly
			// ready), on a mace threat at any range, or when low on
			// HP; lower it when the threat is gone so the bot can
			// swing freely.
			boolean wantBlock = DockBrain.shouldBlock(dist, targetAttackReady, maceThreat,
					bot.getHealth(), bot.getMaxHealth());
			if (wantBlock && !state.smashing
					&& bot.getOffhandItem().is(Items.SHIELD) && !bot.isUsingItem()) {
				bot.startUsingItem(InteractionHand.OFF_HAND);
			} else if (bot.isUsingItem() && bot.getUseItem().is(Items.SHIELD) && !wantBlock) {
				bot.stopUsingItem();
			}
		}

		// Movement: strafe around the target, close the gap, sprint when far.
		moveBot(bot, state, target, dist, false);
	}

	// ---- Crystal / anchor PvP ---------------------------------------------------

	/**
	 * Crystal PvP, one tick. A 3-step state machine (after the
	 * reference's BotCrystalPvp, re-implemented): place obsidian next
	 * to the target → place the end crystal on it → retreat to a safe
	 * distance and detonate it with a melee swing at the crystal
	 * (server-side attack has no reach check, so the swing lands from
	 * 5+ blocks). Returns true while the sequence is running (normal
	 * melee pauses); false when crystal PvP does not apply (wrong
	 * mode, target inside or within 8 blocks of the arena, out of
	 * range, on cooldown, or out of obsidian/crystals) so the bot
	 * fights normally instead.
	 * The sequence moves the bot itself (walk in to place, back away
	 * to detonate). Retries are bounded (3 per step) and a failure
	 * resets the machine instead of looping forever.
	 */
	private static boolean tickCrystal(ServerPlayer bot, BotState state,
			ServerPlayer target, double dist, long now) {
		ServerLevel world = bot.level();
		if (state.crystalStep == 0) {
			// ARENA BAN, made consistent (fix round 3, C1+C2): the
			// attempt gate used to refuse only within margin 2 of
			// the protection circle, but DockMod blocks crystal USE
			// within BLAST_MARGIN 8 of the arena and discards crystal
			// entities within margin 8 — so in the ~6-block band
			// outside the wall the bot placed obsidian, failed the
			// crystal step 3x, reset, and retried every 8 s forever.
			// The gate now uses the same 8-block margin, so the
			// sequence never starts where it cannot finish. Crystal
			// PvP genuinely works 9+ blocks outside the wall.
			boolean nearArena = DockArena.isNearProtected(target.blockPosition(), DockArena.BLAST_MARGIN);
			if (nearArena && DockPvpMode.usesCrystal(CURRENT_MODE)
					&& dist >= DockBrain.CRYSTAL_MIN_RANGE && dist <= DockBrain.CRYSTAL_MAX_RANGE
					&& target.onGround()) {
				// Chat feedback EVERY time the mode is on but the
				// arena bans the blast (throttled to once per 10 s,
				// not every tick) — the old code only mentioned it
				// once, at /dock mode time.
				if (now - state.lastArenaWarnMs >= 10000) {
					state.lastArenaWarnMs = now;
					target.sendSystemMessage(Component.literal("§eDok: crystal PvP is off inside/near the arena (a blast would crater it) — fighting melee. Step 9+ blocks outside the wall for crystals."), false);
				}
			}
			if (!DockBrain.shouldAttemptCrystal(CURRENT_MODE, dist, target.onGround(),
					nearArena, now, state.lastCrystalMs)) {
				return false;
			}
			if (findStack(bot, Items.OBSIDIAN) == null || findStack(bot, Items.END_CRYSTAL) == null) {
				return false;
			}
			BlockPos at = findPlacementPos(world, target.blockPosition(), bot.blockPosition());
			if (at == null) {
				state.lastCrystalMs = now;
				return false;
			}
			state.crystalObsidianPos = at;
			state.crystalStep = 1;
			state.crystalFails = 0;
			DockMod.LOGGER.info("[Dok] {} starting crystal PvP at {}", state.name, at);
			return true;
		}
		BlockPos at = state.crystalObsidianPos;
		if (at == null) {
			state.crystalStep = 0;
			return false;
		}
		if (state.crystalStep == 1) {
			// Step 1: place the obsidian. Walk in first if too far to reach it.
			if (bot.blockPosition().distSqr(at) > 20.25) {
				moveBot(bot, state, target, dist, false);
				return true;
			}
			aimAtBlock(bot, at);
			InteractionResult result = placeBlockAt(bot, at, Items.OBSIDIAN);
			if (result == InteractionResult.SUCCESS || result == InteractionResult.CONSUME) {
				state.crystalStep = 2;
				state.crystalFails = 0;
				return true;
			}
			if (++state.crystalFails >= 3) {
				DockMod.LOGGER.info("[Dok] {} crystal PvP: obsidian placement failed, resetting", state.name);
				resetCrystal(state, now);
			}
			return true;
		}
		if (state.crystalStep == 2) {
			// Step 2: place the end crystal on the obsidian.
			if (!world.getBlockState(at).is(Blocks.OBSIDIAN)) {
				state.crystalStep = 1;
				return true;
			}
			if (!world.getBlockState(at.above()).isAir()) {
				resetCrystal(state, now);
				return true;
			}
			if (bot.blockPosition().distSqr(at) > 20.25) {
				moveBot(bot, state, target, dist, false);
				return true;
			}
			aimAtBlock(bot, at);
			InteractionResult result = useBlockAt(bot, at, Items.END_CRYSTAL);
			if (result == InteractionResult.SUCCESS || result == InteractionResult.CONSUME) {
				state.crystalStep = 3;
				state.crystalFails = 0;
				return true;
			}
			if (++state.crystalFails >= 3) {
				DockMod.LOGGER.info("[Dok] {} crystal PvP: crystal placement failed, resetting", state.name);
				resetCrystal(state, now);
			}
			return true;
		}
		// Step 3: detonate. Retreat first, then swing at the crystal.
		EndCrystal crystal = findCrystal(world, at);
		if (crystal == null) {
			if (++state.crystalFails >= 3) {
				resetCrystal(state, now);
			} else {
				state.crystalStep = 2;
			}
			return true;
		}
		double blastDist = bot.position().distanceTo(crystal.position());
		if (DockBrain.shouldRetreatFromBlast(blastDist)) {
			moveBot(bot, state, target, dist, true);
			return true;
		}
		aimAt(bot, crystal.getEyePosition());
		if (attack(bot, state, crystal)) {
			DockMod.LOGGER.info("[Dok] {} detonated an end crystal", state.name);
			resetCrystal(state, now);
		}
		return true;
	}

	private static void resetCrystal(BotState state, long now) {
		state.crystalStep = 0;
		state.crystalObsidianPos = null;
		state.crystalFails = 0;
		state.lastCrystalMs = now;
	}

	/**
	 * Anchor PvP, one tick. Same 3-step shape as crystal: place the
	 * respawn anchor next to the target → charge it with glowstone →
	 * retreat to a safe distance and detonate it by right-clicking it.
	 * Anchors only explode outside the Nether (Overworld/End), so the
	 * gate requires that dimension. Returns true while the sequence is
	 * running; false when anchor PvP does not apply.
	 */
	private static boolean tickAnchor(ServerPlayer bot, BotState state,
			ServerPlayer target, double dist, long now) {
		ServerLevel world = bot.level();
		if (state.anchorStep == 0) {
			// ARENA BAN, made consistent (fix round 3, C1+C2 — same
			// as crystal: the gate used margin 2, DockMod blocks
			// anchor use within BLAST_MARGIN 8). The sequence never
			// starts where it cannot finish; anchor PvP genuinely
			// works 9+ blocks outside the wall.
			boolean nearArena = DockArena.isNearProtected(target.blockPosition(), DockArena.BLAST_MARGIN);
			boolean anchorExplodes = world.dimension() == Level.OVERWORLD
					|| world.dimension() == Level.END;
			if (nearArena && DockPvpMode.usesAnchor(CURRENT_MODE)
					&& dist >= DockBrain.ANCHOR_MIN_RANGE && dist <= DockBrain.ANCHOR_MAX_RANGE
					&& target.onGround()) {
				if (now - state.lastArenaWarnMs >= 10000) {
					state.lastArenaWarnMs = now;
					target.sendSystemMessage(Component.literal("§eDok: anchor PvP is off inside/near the arena (a blast would crater it) — fighting melee. Step 9+ blocks outside the wall for anchors."), false);
				}
			}
			if (!DockBrain.shouldAttemptAnchor(CURRENT_MODE, dist, target.onGround(),
					nearArena, bot.getHealth(), bot.getMaxHealth(),
					anchorExplodes, now, state.lastAnchorMs)) {
				return false;
			}
			if (findStack(bot, Items.RESPAWN_ANCHOR) == null
					|| findStack(bot, Items.GLOWSTONE) == null) {
				return false;
			}
			BlockPos at = findPlacementPos(world, target.blockPosition(), bot.blockPosition());
			if (at == null) {
				state.lastAnchorMs = now;
				return false;
			}
			state.anchorPos = at;
			state.anchorStep = 1;
			state.anchorFails = 0;
			DockMod.LOGGER.info("[Dok] {} starting anchor PvP at {}", state.name, at);
			return true;
		}
		BlockPos at = state.anchorPos;
		if (at == null) {
			state.anchorStep = 0;
			return false;
		}
		if (state.anchorStep == 1) {
			// Step 1: place the anchor. Walk in first if too far to reach it.
			if (bot.blockPosition().distSqr(at) > 20.25) {
				moveBot(bot, state, target, dist, false);
				return true;
			}
			aimAtBlock(bot, at);
			InteractionResult result = placeBlockAt(bot, at, Items.RESPAWN_ANCHOR);
			if (result == InteractionResult.SUCCESS || result == InteractionResult.CONSUME) {
				state.anchorStep = 2;
				state.anchorFails = 0;
				return true;
			}
			if (++state.anchorFails >= 3) {
				DockMod.LOGGER.info("[Dok] {} anchor PvP: anchor placement failed, resetting", state.name);
				resetAnchor(state, now);
			}
			return true;
		}
		if (state.anchorStep == 2) {
			// Step 2: charge the anchor with glowstone (1 charge is enough to detonate).
			if (!world.getBlockState(at).is(Blocks.RESPAWN_ANCHOR)) {
				state.anchorStep = 1;
				return true;
			}
			int charges = world.getBlockState(at).getValue(RespawnAnchorBlock.CHARGE);
			if (charges >= 1) {
				state.anchorStep = 3;
				state.anchorFails = 0;
				return true;
			}
			if (bot.blockPosition().distSqr(at) > 20.25) {
				moveBot(bot, state, target, dist, false);
				return true;
			}
			aimAtBlock(bot, at);
			InteractionResult result = useBlockAt(bot, at, Items.GLOWSTONE);
			if (result != InteractionResult.SUCCESS && result != InteractionResult.CONSUME
					&& ++state.anchorFails >= 3) {
				DockMod.LOGGER.info("[Dok] {} anchor PvP: charging failed, resetting", state.name);
				resetAnchor(state, now);
			}
			return true;
		}
		// Step 3: detonate. Retreat first, then right-click the anchor.
		if (!world.getBlockState(at).is(Blocks.RESPAWN_ANCHOR)
				|| world.getBlockState(at).getValue(RespawnAnchorBlock.CHARGE) < 1) {
			state.anchorStep = 2;
			return true;
		}
		double blastDist = bot.position().distanceTo(Vec3.atCenterOf(at));
		if (DockBrain.shouldRetreatFromBlast(blastDist)) {
			moveBot(bot, state, target, dist, true);
			return true;
		}
		aimAtBlock(bot, at);
		InteractionResult result = useBlockAt(bot, at, Items.RESPAWN_ANCHOR);
		if (result == InteractionResult.SUCCESS || result == InteractionResult.CONSUME) {
			DockMod.LOGGER.info("[Dok] {} detonated a respawn anchor", state.name);
		}
		resetAnchor(state, now);
		return true;
	}

	private static void resetAnchor(BotState state, long now) {
		state.anchorStep = 0;
		state.anchorPos = null;
		state.anchorFails = 0;
		state.lastAnchorMs = now;
	}

	/** Best block to place obsidian/anchor on: air with air above, next to the target, closest to the bot.
	 * Fix round 3 (C3): the spot must ALSO have a solid block below
	 * (placeBlockAt hits the block below with face UP — against air
	 * the placement fails 3x and the sequence resets) AND the 1x2
	 * column above it must be free of entities as well as blocks
	 * (EndCrystalItem.useOnBlock FAILS when any entity intersects
	 * that box — the old code happily picked the spot the target or
	 * Dok himself was standing on). */
	private static BlockPos findPlacementPos(ServerLevel world, BlockPos targetPos, BlockPos botPos) {
		BlockPos best = null;
		double bestDist = Double.MAX_VALUE;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (dx == 0 && dz == 0) {
					continue;
				}
				BlockPos at = targetPos.offset(dx, 0, dz);
				if (!world.getBlockState(at).isAir() || !world.getBlockState(at.above()).isAir()) {
					continue;
				}
				// Solid ground below (something to place against).
				BlockPos below = at.below();
				if (world.getBlockState(below).isAir()
						|| world.getBlockState(below).getCollisionShape(world, below).isEmpty()) {
					continue;
				}
				// The 1x2 column above must be free of entities
				// (target / Dok standing over the spot breaks the
				// crystal placement, and the anchor the same way).
				AABB column = new AABB(at.getX(), at.getY() + 1, at.getZ(),
						at.getX() + 1, at.getY() + 3, at.getZ() + 1);
				if (!world.getEntitiesOfClass(Entity.class, column, e -> true).isEmpty()) {
					continue;
				}
				double d = at.distSqr(botPos);
				if (d < bestDist) {
					bestDist = d;
					best = at;
				}
			}
		}
		return best;
	}

	/** The end crystal sitting on the obsidian, if there is one. */
	private static EndCrystal findCrystal(ServerLevel world, BlockPos at) {
		for (EndCrystal crystal : world.getEntitiesOfClass(EndCrystal.class,
				new AABB(at).inflate(2.0), e -> true)) {
			return crystal;
		}
		return null;
	}

	/** Aim at a block's centre (for placing / using it). */
	private static void aimAtBlock(ServerPlayer bot, BlockPos pos) {
		aimAt(bot, Vec3.atCenterOf(pos));
	}

	/** Right-click to PLACE a block item at the given position (hits the block below it, face up). */
	private static InteractionResult placeBlockAt(ServerPlayer bot, BlockPos at, Item item) {
		if (!selectItem(bot, item)) {
			return InteractionResult.FAIL;
		}
		BlockPos below = at.below();
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(below), Direction.UP, below, false);
		return bot.gameMode.useItemOn(bot, bot.level(),
				bot.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	/** Right-click to USE a block at the given position (hits the block itself, face up). */
	private static InteractionResult useBlockAt(ServerPlayer bot, BlockPos at, Item item) {
		if (!selectItem(bot, item)) {
			return InteractionResult.FAIL;
		}
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
		return bot.gameMode.useItemOn(bot, bot.level(),
				bot.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
	}

	// ---- Real eating --------------------------------------------------------------------------

	/** Start a REAL eat action: select the food, raise it, eat ticks run on the server.
	 * Only ever called for cooked beef (hunger) — bots never eat to heal anymore
	 * (fix round 3), so there is no heal flag on this method at all. */
	private static void startEating(ServerPlayer bot, BotState state, Item food) {
		if (!selectItem(bot, food)) {
			return;
		}
		bot.startUsingItem(InteractionHand.MAIN_HAND);
		state.eating = true;
		state.eatStartTick = bot.tickCount;
		state.eatItem = food;
		DockMod.LOGGER.info("[Dok] {} started eating {}", state.name, BuiltInRegistries.ITEM.getKey(food));
	}

	/** Advance an in-progress eat; vanilla finishes it after EAT_TICKS. */
	private static void tickEating(ServerPlayer bot, BotState state, long now) {
		if (!bot.isUsingItem()) {
			// Vanilla finished the eat (item consumed, effects applied).
			finishEating(bot, state, now, true);
			return;
		}
		if (bot.tickCount - state.eatStartTick >= DockBrain.EAT_TICKS + DockBrain.EAT_FALLBACK_GRACE_TICKS) {
			// FALLBACK (honest): fake players do not always get their
			// use-ticks progressed by the server, so the eat never
			// finishes on its own. Force it: stop, consume one, apply
			// the food's effects ourselves. Logged, not silent.
			bot.stopUsingItem();
			if (consume(bot, state, state.eatItem)) {
				// Hunger only: the only food a bot ever eats now is
				// cooked beef. No golden-apple effects, no instant
				// heal — the enchanted-apple 5-minute Resistance /
				// Regeneration II effect is gone (fix round 3).
				bot.getFoodData().eat(8, 0.8f);
			}
			DockMod.LOGGER.info("[Dok] {} real-eat fallback applied for {} (vanilla use-tick did not finish)",
					state.name, BuiltInRegistries.ITEM.getKey(state.eatItem));
			finishEating(bot, state, now, true);
		}
	}

	private static void finishEating(ServerPlayer bot, BotState state, long now, boolean finished) {
		if (finished) {
			state.lastFoodMs = now;
		}
		state.eating = false;
		state.eatStartTick = -1;
		state.eatItem = null;
	}

	// ---- Throwables ----------------------------------------------------------------------

	/** Throw a splash potion at Dok's own feet (self-buff / self-heal). */
	private static boolean throwSplashPotion(ServerPlayer bot, BotState state, String potionId) {
		ItemStack stack = findSplashPotion(bot, potionId);
		if (stack == null) {
			return false;
		}
		if (!selectItem(bot, Items.SPLASH_POTION)) {
			return false;
		}
		// Throw it: the use() call on the held stack creates the thrown
		// potion entity and consumes one from the stack (vanilla rules).
		bot.getMainHandItem().use(bot.level(), bot, InteractionHand.MAIN_HAND);
		DockMod.LOGGER.info("[Dok] {} threw splash {}", state.name, potionId);
		return true;
	}

	/** Throw a throwable item (XP bottle) from the bot's hand. */
	private static boolean throwItem(ServerPlayer bot, BotState state, Item item) {
		if (!selectItem(bot, item)) {
			return false;
		}
		bot.getMainHandItem().use(bot.level(), bot, InteractionHand.MAIN_HAND);
		DockMod.LOGGER.info("[Dok] {} threw {}", state.name, BuiltInRegistries.ITEM.getKey(item));
		return true;
	}

	/**
	 * Throw a REAL ender pearl at the target, like a player does.
	 * The pearl is a thrown entity: it flies in an arc, the target
	 * can move away while it is in the air, and vanilla teleports Dok
	 * only when it LANDS (plus the usual pearl fall damage). The
	 * item's own use() call creates the entity, plays the sound,
	 * applies the 20-tick pearl cooldown and consumes one pearl — so
	 * this must NOT also call consume() (that would eat two pearls).
	 * The throw is lobbed: aim above the target's predicted position
	 * (see {@link DockBrain#pearlAimUp}) so the pearl arcs down near
	 * them instead of thudding into the ground halfway there.
	 */
	private static boolean throwPearlAt(ServerPlayer bot, BotState state,
			ServerPlayer target, double dist) {
		if (findStack(bot, Items.ENDER_PEARL) == null) {
			return false;
		}
		if (!selectItem(bot, Items.ENDER_PEARL)) {
			return false;
		}
		double lead = DockBrain.leadTicks(dist);
		double[] predicted = DockBrain.predictPosition(
				target.position().x, target.getEyePosition().y, target.position().z,
				target.getDeltaMovement().x, target.getDeltaMovement().y, target.getDeltaMovement().z, lead);
		double aimUp = DockBrain.pearlAimUp(dist);
		aimAt(bot, new Vec3(predicted[0], predicted[1] + aimUp, predicted[2]));
		bot.getMainHandItem().use(bot.level(), bot, InteractionHand.MAIN_HAND);
		DockMod.LOGGER.info("[Dok] {} threw an ender pearl at his target", state.name);
		return true;
	}

	/**
	 * Escape routine when Dok is stuck inside a cobweb. This only
	 * ever REMOVES a web someone else placed on him — Dok never
	 * places cobwebs (fix round 3). The jump out is vanilla-height.
	 */
	private static void tickCobwebEscape(ServerPlayer bot, BotState state) {
		ServerLevel world = bot.level();
		boolean inCobweb = world.getBlockState(bot.blockPosition()).is(Blocks.COBWEB);
		if (!inCobweb) {
			state.cobwebTicks = 0;
			return;
		}
		state.cobwebTicks++;
		if (DockBrain.shouldEscapeCobweb(true, state.cobwebTicks)) {
			// Break the web under him, then jump clear.
			world.setBlock(bot.blockPosition(), Blocks.AIR.defaultBlockState(), 3);
			bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, DockBrain.JUMP_VELOCITY, bot.getDeltaMovement().z));
			state.cobwebTicks = 0;
			DockMod.LOGGER.info("[Dok] {} broke out of a cobweb", state.name);
		}
	}

	// ---- Combat helpers ----------------------------------------------------------------------------

	/**
	 * One melee swing, gated on the attack cooldown (miss/mistake
	 * rolls apply). Returns true when the bot actually swung.
	 * Server-side {@code Player.attack} has no reach check, so
	 * a swing at a crystal entity detonates it even from a few blocks
	 * away (the reference does the same).
	 */
	private static boolean attack(ServerPlayer bot, BotState state, Entity target) {
		if (bot.isUsingItem()) {
			bot.stopUsingItem();
		}
		if (bot.getAttackStrengthScale(0.5f) < 0.9f) {
			return false;
		}
		if (DockBrain.shouldMiss(bot.getRandom().nextDouble())) {
			return false;
		}
		if (DockBrain.shouldMistake(bot.getRandom().nextDouble())) {
			return false;
		}
		bot.attack(target);
		bot.resetAttackStrengthTicker();
		// W-tap (reference: BotNavigation.startWtap / wtapActive): after
		// landing a hit on a player, release sprint for a couple of
		// ticks so the next sprint re-engages — the knockback reset a
		// real player gets from tapping W after each hit. moveBot
		// consumes the flag. Crystals are not players: no W-tap there.
		if (target instanceof Player) {
			state.wtapTicksLeft = DockBrain.WTAP_TICKS;
		}
		return true;
	}

	/**
	 * The mace-smash hit. This BYPASSES the vanilla attack-cooldown
	 * gate on purpose (fix round 3, R1 — proven from the 1.21.1
	 * server bytecode by Agent B): Player.tick() resets the attack
	 * cooldown whenever the held item changes, and the mace's attack
	 * speed is 0.6/s (~33-tick cooldown), but the wind-charge jump
	 * lasts ~22 ticks with only ~11 falling — so the cooldown-gated
	 * attack() could never fire before Dok landed, and the smash
	 * could never land at all. The 4 s smash cooldown (lastSmashMs)
	 * is the rate limit instead, and the smash costs a wind charge.
	 * Same hit + W-tap bookkeeping as attack(), just without the
	 * cooldown gate.
	 */
	private static void smashHit(ServerPlayer bot, BotState state, Entity target) {
		if (bot.isUsingItem()) {
			bot.stopUsingItem();
		}
		bot.attack(target);
		bot.resetAttackStrengthTicker();
		if (target instanceof Player) {
			state.wtapTicksLeft = DockBrain.WTAP_TICKS;
		}
		DockMod.LOGGER.info("[Dok] {} landed a mace smash on {}", state.name,
				target instanceof Player p ? p.getName().getString() : target.getType().toString());
	}

	/** Swing at the target if he is in melee range and the cooldown is ready. */
	private static boolean tryAttack(ServerPlayer bot, BotState state,
			Player target, double dist) {
		// Human reaction (no first swing until the reaction window
		// after acquiring this target has ended) + melee reach.
		if (!DockBrain.canMeleeAttack(dist, bot.tickCount, state.reactionUntilTick)) {
			return false;
		}
		return attack(bot, state, target);
	}

	/** Smooth aim: turn toward the predicted eye position, at most 25°/tick yaw
	 * and 15°/tick pitch — the head turns over several ticks like a
	 * real player's mouse, it never snaps. (Yaw was already smoothed;
	 * pitch used to snap instantly — fix round 3.) */
	private static void aimAt(ServerPlayer bot, Vec3 eyePos) {
		Vec3 from = bot.getEyePosition();
		double dx = eyePos.x - from.x;
		double dy = eyePos.y - from.y;
		double dz = eyePos.z - from.z;
		double targetYaw = DockBrain.yawTo(from.x, from.z, eyePos.x, eyePos.z);
		double newYaw = DockBrain.turnYaw(bot.getYRot(), targetYaw, DockBrain.TURN_MAX_STEP_DEGREES);
		bot.setYRot((float) newYaw);
		bot.setYHeadRot((float) newYaw);
		double horizontal = Math.sqrt(dx * dx + dz * dz);
		double pitch = -Math.toDegrees(Math.atan2(dy, horizontal));
		double newPitch = DockBrain.turnPitch(bot.getXRot(), pitch,
				DockBrain.TURN_MAX_STEP_PITCH_DEGREES);
		bot.setXRot((float) newPitch);
	}

	/** Idle wander: drift to a random point within ~10 blocks of home. */
	private static void wander(ServerPlayer bot, BotState state) {
		if (state.wanderTarget == null
				|| DockBrain.shouldPickWanderTarget(bot.tickCount - state.wanderPickTick)) {
			double angle = bot.getRandom().nextDouble() * Math.PI * 2;
			double radius = bot.getRandom().nextDouble() * DockBrain.WANDER_RADIUS;
			Vec3 home = state.homePos;
			state.wanderTarget = new Vec3(home.x + Math.cos(angle) * radius, home.y,
					home.z + Math.sin(angle) * radius);
			state.wanderPickTick = bot.tickCount;
		}
		Vec3 to = state.wanderTarget.subtract(bot.position());
		to = new Vec3(to.x, 0.0, to.z);
		if (to.lengthSqr() < 0.25) {
			return;
		}
		Vec3 forward = to.normalize();
		aimAt(bot, new Vec3(state.wanderTarget.x, bot.getEyePosition().y, state.wanderTarget.z));
		bot.move(MoverType.SELF, forward.scale(0.12));
		if (bot.horizontalCollision && bot.onGround()) {
			// Rate-limited auto-jump (float fix): never hop every tick.
			tryAutoJump(bot, state);
		}
	}

	/**
	 * One vanilla-height automatic jump (wall / stuck recovery).
	 * Rate-limited to one per {@link DockBrain#AUTO_JUMP_COOLDOWN_TICKS}
	 * ticks and only from the ground — the old code jumped every tick
	 * the bot touched a wall (or the player he was pressing into),
	 * so he hovered slightly airborne ("halka sa hawa mein hai") and
	 * every onGround gate (smash, jump-crit) failed most of the time.
	 * Deliberate jumps (mace smash, jump-crit) do NOT use this — they
	 * have their own cooldowns.
	 */
	private static void tryAutoJump(ServerPlayer bot, BotState state) {
		if (!bot.onGround()) {
			return;
		}
		if (!DockBrain.shouldAutoJump(bot.tickCount - state.lastAutoJumpTick)) {
			return;
		}
		bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, DockBrain.JUMP_VELOCITY, bot.getDeltaMovement().z));
		state.lastAutoJumpTick = bot.tickCount;
	}

	/** Strafe + approach movement, applied with a collision-aware move. */
	private static void moveBot(ServerPlayer bot, BotState state,
			ServerPlayer target, double dist, boolean retreating) {
		Vec3 to = target.position().subtract(bot.position());
		to = new Vec3(to.x, 0.0, to.z);
		if (to.lengthSqr() < 0.0001) {
			return;
		}
		Vec3 forward = to.normalize();
		// TIME-BOXED STRAFING (fix round 3, reference:
		// BotNavigation.updateStrafe — 8 + random * 11 ticks per
		// burst, then flip). The old code flipped every 30 ticks on
		// the dot, so Dok orbited like a metronome. Now he strafes in
		// short 8–18 tick bursts and sometimes pauses between them
		// to run straight — a real player strafes in bursts, he does
		// not circle forever. Strafe is still only a sideways dodge
		// added to forward motion, never a replacement for it (see
		// the circling-bug fix below).
		double strafeAmount = dist <= DockBrain.MELEE_RANGE ? 0.3 : 0.6;
		if (state.strafePauseTicksLeft > 0) {
			// Pause between bursts: run straight, no sideways dodge.
			state.strafePauseTicksLeft--;
			strafeAmount = 0.0;
		} else {
			if (state.strafeTicksLeft <= 0) {
				state.strafeDir = -state.strafeDir;
				state.strafeTicksLeft = DockBrain.strafeBurstTicks(bot.getRandom().nextInt(11));
				if (DockBrain.shouldStrafePause(bot.getRandom().nextDouble())) {
					state.strafePauseTicksLeft = DockBrain.strafePauseTicks(bot.getRandom().nextInt(5));
				}
			}
			state.strafeTicksLeft--;
		}
		Vec3 strafe = new Vec3(-forward.z, 0.0, forward.x).scale(state.strafeDir);
		// FIX (circling bug): the old code stopped closing in at 2.5
		// blocks (forward 0 in the 1.5–2.5 band) and only strafed —
		// so the bot orbited the player at ~2 blocks forever,
		// strafing instead of fighting. Now the bot ALWAYS presses
		// into the target until he is right on top of him (inside
		// 1.2 blocks he backs off a little so he doesn't stand inside
		// the player). Strafe is a sideways dodge added to forward
		// motion, never a replacement for it — and it is weaker in
		// melee (a dodge) than at range.
		double forwardAmount = retreating ? -1.0 : (dist > 1.2 ? 1.0 : -0.6);
		// W-TAP: for 2 ticks after landing a hit, sprint is released
		// (see attack()) so the next sprint re-engages — the
		// knockback reset a real player gets from tapping W.
		boolean wtapping = state.wtapTicksLeft > 0;
		if (wtapping) {
			state.wtapTicksLeft--;
		}
		boolean sprint = !retreating && !wtapping && DockBrain.shouldSprint(dist);
		bot.setSprinting(sprint);
		double speed = sprint ? 0.28 : 0.20; // blocks per tick
		Vec3 delta = forward.scale(forwardAmount * speed).add(strafe.scale(strafeAmount * speed));
		bot.move(MoverType.SELF, delta);

		// Water: swim up and keep moving instead of sinking.
		if (DockBrain.shouldSwimUp(bot.isInWater())) {
			bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x,
					Math.max(bot.getDeltaMovement().y, 0.4), bot.getDeltaMovement().z));
		}
		// NO bunny-hop anymore (fix round 3 — removed): the old code
		// hopped every tick while sprinting on the ground, so Dok was
		// almost never actually on the ground — he hovered slightly
		// airborne, and the smash / jump-crit onGround gates failed
		// most of the time. A sprinting bot now stays grounded like
		// a normal sprinting player (R2: the smash window stays
		// grounded in the 2–7 band too).
		// Stuck detection: barely moved while trying to move → jump and
		// strafe the other way instead of pushing into the wall forever.
		if (bot.tickCount - state.lastPosTick >= DockBrain.STUCK_TICKS) {
			double moved = bot.position().distanceTo(state.lastPos);
			if (DockBrain.isStuck(moved, DockBrain.STUCK_TICKS) && !state.smashing) {
				state.strafeDir = -state.strafeDir;
				tryAutoJump(bot, state);
				DockMod.LOGGER.info("[Dok] {} stuck — flipping strafe and jumping", state.name);
			}
			state.lastPos = bot.position();
			state.lastPosTick = bot.tickCount;
		}
		// Wall jump: if a wall blocks the way, jump it instead of
		// pushing into it forever. Rate-limited (tryAutoJump) so
		// pressing into the player does not hop every tick. Never
		// during a smash.
		if (bot.horizontalCollision && bot.onGround() && !state.smashing) {
			tryAutoJump(bot, state);
		}
	}
}

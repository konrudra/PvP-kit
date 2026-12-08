package com.rudra.pvpkit;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Prediction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Dock — the fighting AI bot, v2 (26.x / Mojang-names build).
 *
 * <p><b>Dock IS a player.</b> He is a real {@link ServerPlayer} (a "fake
 * player") with a {@link GameProfile} named "Dock", registered in the
 * server's player list through a {@link FakeConnection} that drops every
 * packet (the same trick the Carpet mod uses for fake players). He
 * renders with a player model and a real player skin — the skin of the
 * player who spawned him (copied from that player's profile textures).
 * If the spawner has no skin, Dock renders with the default Steve skin.
 * The user's skin PNG cannot be served as a skin by a server-side mod
 * (skins come from Mojang's texture server), so it is not embedded; if
 * you spawn Dock while wearing that skin, Dock wears it too.</p>
 *
 * <p>How he fights (decisions in {@link DockBrain}): strafing, sprinting,
 * bow at range, wind-charge jump + mace smash from above (then he lands
 * and keeps fighting on the ground like a normal player — he never
 * flies), ender-pearl gap close, golden-apple heal, totem in the off
 * hand when nearly dead. 80 HP, fast, hits hard, drops his kit when
 * killed (unless the keepInventory gamerule is on). Joining the player
 * list broadcasts "Dock joined the game" and shows him in the tab list.</p>
 */
public final class DockBot {
	private DockBot() {
	}

	public static final String BOT_NAME = "Dock";

	/** Hotbar slots for Dock's weapons. */
	private static final int SLOT_SWORD = 0;
	private static final int SLOT_MACE = 1;
	private static final int SLOT_BOW = 2;
	private static final int SLOT_AXE = 3;

	/** Per-bot fight state, keyed by bot UUID. */
	private static final Map<UUID, BotState> BOTS = new HashMap<>();

	private static final class BotState {
		final ServerPlayer bot;
		/** The network handler registered for this bot at spawn time. */
		final ServerGamePacketListenerImpl handler;
		int strafeDir = 1;
		long lastSmashMs = 0;
		long lastPearlMs = 0;
		long lastHealMs = 0;
		int bowDrawStartTick = -1;
		int lastBowShotTick = -1000;
		boolean smashing = false;

		BotState(ServerPlayer bot, ServerGamePacketListenerImpl handler) {
			this.bot = bot;
			this.handler = handler;
		}
	}

	private static AttributeInstance attribute(ServerPlayer bot,
			net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute) {
		AttributeInstance instance = bot.getAttribute(attribute);
		if (instance == null) {
			throw new IllegalStateException("Dock is missing attribute: " + attribute);
		}
		return instance;
	}

	/** Spawn Dock next to the player and make him fight. */
	public static ServerPlayer spawn(ServerPlayer player) {
		ServerLevel world = player.level();
		MinecraftServer server = world.getServer();

		// A fresh profile named Dock. Skin = the spawner's skin, copied
		// from their profile textures (a real player skin, not a mob).
		GameProfile profile = new GameProfile(UUID.randomUUID(), BOT_NAME);
		for (Property property : player.getGameProfile().properties().get("textures")) {
			profile.properties().put("textures", property);
		}

		ServerPlayer bot = new ServerPlayer(server, world, profile, ClientInformation.createDefault());

		// Register him in the player list through a connection that goes
		// nowhere. This is what makes him a visible player entity.
		// (v2.0.1: FakeConnection no longer throws inside placeNewPlayer
		// — see FakeConnection.setupInboundProtocol.)
		FakeConnection connection = new FakeConnection();
		CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
		bot.connection = new ServerGamePacketListenerImpl(server, connection, bot, cookie);
		server.getPlayerList().placeNewPlayer(connection, bot, cookie);

		// placeNewPlayer may move a new player to the world spawn, so
		// place Dock next to his challenger afterwards. Teleport (not
		// setPos): a proper teleport updates the bot's tracked position
		// and the network handler, so other players actually see him
		// where he is. Same approach as Herobot's BotPlayer.createFake.
		Vec3 pos = player.position();
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		double x = pos.x + Math.cos(angle) * 2.5;
		double z = pos.z + Math.sin(angle) * 2.5;
		bot.teleportTo(bot.level(), x, pos.y, z, Set.of(), player.getYRot(), 0.0f, false);

		// Stats: 40 hearts, faster, harder hits.
		attribute(bot, Attributes.MAX_HEALTH).setBaseValue(KitSpec.BOT_MAX_HEALTH);
		bot.setHealth(KitSpec.BOT_MAX_HEALTH);
		attribute(bot, Attributes.MOVEMENT_SPEED).setBaseValue(KitSpec.BOT_MOVEMENT_SPEED);
		attribute(bot, Attributes.ATTACK_DAMAGE).setBaseValue(KitSpec.BOT_ATTACK_DAMAGE);

		// Same enchanted netherite kit as the player.
		equipKit(bot, world);

		BOTS.put(bot.getUUID(), new BotState(bot, bot.connection));
		player.sendSystemMessage(Component.literal("§6§lDock §r§ahas entered the fight! Good luck."), false);
		DockMod.LOGGER.info("[Dock] Spawned fake-player bot Dock for {}",
				player.getName().getString());
		return bot;
	}

	/** Hand Dock the kit: weapons in the hotbar, armour worn, rest in inventory. */
	private static void equipKit(ServerPlayer bot, ServerLevel world) {
		for (ItemStack stack : PvpKit.build(world)) {
			Item item = stack.getItem();
			if (item == Items.NETHERITE_SWORD) {
				bot.getInventory().setItem(SLOT_SWORD, stack);
			} else if (item == Items.MACE) {
				bot.getInventory().setItem(SLOT_MACE, stack);
			} else if (item == Items.BOW) {
				bot.getInventory().setItem(SLOT_BOW, stack);
			} else if (item == Items.NETHERITE_AXE) {
				bot.getInventory().setItem(SLOT_AXE, stack);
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
				// Dock never flies — the elytra in the kit is for the
				// player only, so the bot does not even carry one.
			} else if (!bot.getInventory().add(stack)) {
				bot.drop(stack, false, Prediction.SERVER_ONLY);
			}
		}
		bot.getInventory().setSelectedSlot(SLOT_SWORD);
	}

	/** Remove every living Dock bot. Returns how many were removed. */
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
					DockMod.LOGGER.warn("[Dock] PlayerList.remove failed, discarding: {}", e.toString());
					bot.discard();
				}
				removed++;
			}
			BOTS.remove(uuid);
		}
		return removed;
	}

	/** Count living Dock bots. */
	public static int count(MinecraftServer server) {
		int n = 0;
		for (BotState state : BOTS.values()) {
			if (state != null && state.bot != null && state.bot.isAlive()) {
				n++;
			}
		}
		return n;
	}

	/** Nearest real (non-Dock) player to the bot, within 48 blocks, or null. */
	private static ServerPlayer nearestTarget(ServerPlayer bot, MinecraftServer server) {
		ServerPlayer best = null;
		double bestDist = 48.0;
		for (ServerPlayer candidate : server.getPlayerList().getPlayers()) {
			if (candidate == bot || BOTS.containsKey(candidate.getUUID()) || !candidate.isAlive()) {
				continue;
			}
			double dist = bot.position().distanceTo(candidate.position());
			if (dist < bestDist) {
				bestDist = dist;
				best = candidate;
			}
		}
		return best;
	}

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

	/** Consume one item from the bot's inventory, if he has one. */
	private static boolean consume(ServerPlayer bot, Item item) {
		ItemStack stack = findStack(bot, item);
		if (stack == null) {
			return false;
		}
		stack.shrink(1);
		// Proof of who used what: every item Dock consumes is logged with
		// his name, so in-game testing can show the player never uses
		// anything — only Dock does. See the HARD GUARD in onServerTick.
		DockMod.LOGGER.info("[Dock] Dock used {}", BuiltInRegistries.ITEM.getKey(item));
		return true;
	}

	/** Select a hotbar slot as Dock's main hand. */
	private static void selectSlot(ServerPlayer bot, int slot) {
		if (bot.getInventory().getSelectedSlot() != slot) {
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.getInventory().setSelectedSlot(slot);
		}
	}

	/**
	 * Called every server tick (END_SERVER_TICK). Drives every Dock bot:
	 * target, strafe, sprint, weapon, bow, mace smash, pearl, heal, totem.
	 *
	 * <p><b>HARD GUARD — 100% of the automation belongs to Dock, 0% to
	 * the player.</b> The AI may ONLY ever act on the exact bot object
	 * created in {@link #spawn}. No player-list lookup by UUID happens
	 * here, so a real player object can never reach {@link #tickBot}.
	 * On top of that, a bot is ticked only if his UUID is still in
	 * {@code BOTS}, his profile name is "Dock", and his network handler
	 * is the one registered at spawn and points back at him. If ANY check
	 * fails, the entry is dropped and the entity is never acted on —
	 * the real player is never made to pearl, wind-charge, eat, shield,
	 * or do anything else automatically, ever.</p>
	 */
	public static void onServerTick(MinecraftServer server) {
		if (BOTS.isEmpty()) {
			return;
		}
		long now = System.currentTimeMillis();
		Iterator<Map.Entry<UUID, BotState>> it = BOTS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, BotState> entry = it.next();
			BotState state = entry.getValue();
			ServerPlayer bot = state == null ? null : state.bot;
			if (bot == null || !bot.isAlive()
					|| !entry.getKey().equals(bot.getUUID())
					|| !BOTS.containsKey(bot.getUUID())
					|| !BOT_NAME.equals(bot.getGameProfile().name())
					|| state.handler == null || bot.connection != state.handler
					|| bot.connection.player != bot) {
				DockMod.LOGGER.warn("[Dock] HARD GUARD: refusing to tick {} (uuid={}, name={}, handlerOk={}) — not Dock, removing entry",
						bot == null ? "null" : bot.getClass().getSimpleName(),
						bot == null ? entry.getKey() : bot.getUUID(),
						bot == null ? "?" : bot.getGameProfile().name(),
						bot != null && state != null && bot.connection == state.handler);
				it.remove();
				continue;
			}
			tickBot(bot, state, server, now);
		}
	}

	private static void tickBot(ServerPlayer bot, BotState state, MinecraftServer server, long now) {
		ServerPlayer target = nearestTarget(bot, server);
		if (target == null) {
			// Nobody to fight: stand down.
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.setSprinting(false);
			return;
		}
		Vec3 botPos = bot.position();
		Vec3 targetPos = target.position();
		double dist = botPos.distanceTo(targetPos);

		// Always face the target.
		bot.lookAt(EntityAnchorArgument.Anchor.EYES, target.getEyePosition());

		// Off hand: totem when nearly dead, shield otherwise.
		if (DockBrain.shouldHoldTotem(bot.getHealth(), bot.getMaxHealth())) {
			if (!bot.getOffhandItem().is(Items.TOTEM_OF_UNDYING) && findStack(bot, Items.TOTEM_OF_UNDYING) != null) {
				consume(bot, Items.TOTEM_OF_UNDYING);
				bot.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
			}
		} else if (!bot.getOffhandItem().is(Items.SHIELD) && findStack(bot, Items.SHIELD) != null) {
			bot.setItemSlot(EquipmentSlot.OFFHAND, findStack(bot, Items.SHIELD).copy());
		}

		// Heal: golden apple when hurt.
		if (DockBrain.shouldHeal(bot.getHealth(), bot.getMaxHealth(), now, state.lastHealMs)
				&& consume(bot, Items.GOLDEN_APPLE)) {
			bot.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
			bot.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 0));
			bot.heal(4.0f);
			state.lastHealMs = now;
		}

		// Gap close: ender pearl when far away.
		if (DockBrain.shouldPearl(dist, now, state.lastPearlMs) && consume(bot, Items.ENDER_PEARL)) {
			Vec3 to = targetPos.subtract(botPos).normalize();
			double x = targetPos.x - to.x * 3.0;
			double z = targetPos.z - to.z * 3.0;
			bot.teleportTo(bot.level(), x, targetPos.y + 0.5, z, Set.of(), bot.getYRot(), 0.0f, false);
			state.lastPearlMs = now;
			DockMod.LOGGER.info("[Dock] Dock pearled to his target");
		}

		// Weapon choice.
		boolean smashReady = now - state.lastSmashMs >= DockBrain.SMASH_COOLDOWN_MS;
		DockBrain.Weapon weapon = DockBrain.chooseWeapon(dist, smashReady);

		if (weapon == DockBrain.Weapon.BOW) {
			selectSlot(bot, SLOT_BOW);
			// Draw the bow, release at full draw.
			if (state.bowDrawStartTick < 0) {
				bot.startUsingItem(InteractionHand.MAIN_HAND);
				state.bowDrawStartTick = bot.tickCount;
			} else if (bot.tickCount - state.bowDrawStartTick >= DockBrain.BOW_DRAW_TICKS
					&& bot.tickCount - state.lastBowShotTick >= DockBrain.BOW_SHOT_COOLDOWN_TICKS) {
				bot.stopUsingItem();
				state.lastBowShotTick = bot.tickCount;
				state.bowDrawStartTick = -1;
			}
		} else {
			if (state.bowDrawStartTick >= 0) {
				bot.stopUsingItem();
				state.bowDrawStartTick = -1;
			}
			// Mace smash: jump on a wind charge, hit on the way down,
			// then land and keep fighting on the ground. Dock never flies.
			if (DockBrain.shouldSmash(dist, bot.onGround(), now, state.lastSmashMs)
					&& consume(bot, Items.WIND_CHARGE)) {
				selectSlot(bot, SLOT_MACE);
				bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, 0.9, bot.getDeltaMovement().z));
				state.smashing = true;
				state.lastSmashMs = now;
			}
			if (state.smashing) {
				selectSlot(bot, SLOT_MACE);
				if (!bot.onGround() && bot.getDeltaMovement().y < 0.0 && dist <= 3.5) {
					attack(bot, target);
					state.smashing = false;
				} else if (bot.onGround() && bot.getDeltaMovement().y <= 0.0) {
					state.smashing = false;
				}
			} else {
				selectSlot(bot, SLOT_SWORD);
				if (dist <= 3.2) {
					attack(bot, target);
				}
			}
			// Shield up between swings, when the target is close.
			if (dist < 4.0 && !state.smashing && bot.getAttackStrengthScale(0.5f) < 0.8f
					&& bot.getOffhandItem().is(Items.SHIELD) && !bot.isUsingItem()) {
				bot.startUsingItem(InteractionHand.OFF_HAND);
			} else if (bot.isUsingItem() && bot.getUseItem().is(Items.SHIELD)
					&& (dist >= 4.0 || bot.getAttackStrengthScale(0.5f) >= 0.8f)) {
				bot.stopUsingItem();
			}
		}

		// Movement: strafe around the target, close the gap, sprint when far.
		moveBot(bot, state, target, dist);
	}

	/** One melee swing, gated on the attack cooldown. */
	private static void attack(ServerPlayer bot, Player target) {
		if (bot.isUsingItem()) {
			bot.stopUsingItem();
		}
		if (bot.getAttackStrengthScale(0.5f) < 0.9f) {
			return;
		}
		bot.attack(target);
		bot.resetAttackStrengthTicker();
	}

	/** Strafe + approach movement, applied with a collision-aware move. */
	private static void moveBot(ServerPlayer bot, BotState state, ServerPlayer target, double dist) {
		Vec3 to = target.position().subtract(bot.position());
		to = new Vec3(to.x, 0.0, to.z);
		if (to.lengthSqr() < 0.0001) {
			return;
		}
		Vec3 forward = to.normalize();
		// Perpendicular strafe direction, flipping every so often.
		Vec3 strafe = new Vec3(-forward.z, 0.0, forward.x).scale(state.strafeDir);
		if (bot.tickCount % DockBrain.STRAFE_FLIP_TICKS == 0) {
			state.strafeDir = DockBrain.strafeDirection(bot.tickCount);
		}
		double forwardAmount = dist > 2.5 ? 1.0 : (dist < DockBrain.TOO_CLOSE_RANGE ? -0.6 : 0.0);
		boolean sprint = DockBrain.shouldSprint(dist);
		bot.setSprinting(sprint);
		double speed = sprint ? 0.28 : 0.20; // blocks per tick
		Vec3 delta = forward.scale(forwardAmount * speed).add(strafe.scale(0.6 * speed));
		bot.move(MoverType.SELF, delta);
		// Reference-inspired navigation (PVP Bot's BotNavigation, own
		// code): if a wall blocks the way, jump it instead of pushing
		// into it forever. Never during a mace smash — the smash has its
		// own vertical velocity.
		if (bot.horizontalCollision && bot.onGround() && !state.smashing) {
			bot.setDeltaMovement(new Vec3(bot.getDeltaMovement().x, 0.42, bot.getDeltaMovement().z));
		}
	}
}

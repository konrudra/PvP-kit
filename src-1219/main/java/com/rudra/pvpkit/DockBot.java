package com.rudra.pvpkit;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;

import net.minecraft.command.argument.EntityAnchorArgumentType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.network.packet.s2c.play.PositionFlag;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.math.Vec3d;

/**
 * Dock — the fighting AI bot, v2.
 *
 * <p><b>Dock IS a player now.</b> He is a real {@link ServerPlayerEntity}
 * (a "fake player") with a {@link GameProfile} named "Dock", registered in
 * the server's player list through a {@link FakeConnection} that drops
 * every packet (the same trick the Carpet mod uses for fake players).
 * Because he is a player entity, he renders with a player model and a
 * real player skin — the skin of the player who spawned him (copied from
 * that player's profile textures). If the spawner has no skin (offline
 * mode with no textures), Dock renders with the default Steve skin.</p>
 *
 * <p>Honest skin note: a server-side mod cannot serve an arbitrary PNG as
 * a skin — player skins are downloaded by every client from Mojang's
 * texture server, using the texture URL stored in the player's profile.
 * The user's skin PNG (rudra-skin-v2-64x64.png) is therefore <b>not</b>
 * embedded as Dock's texture. If you spawn Dock while wearing that skin,
 * Dock wears it too, because his skin is copied from yours.</p>
 *
 * <p><b>How he fights (pro-player behaviour, decisions in
 * {@link DockBrain}):</b> he strafes around his target, sprints to close
 * gaps, shoots the bow at long range, jumps on a wind charge and mace-
 * smashes down from above (fall = mace bonus damage + critical hit),
 * ender-pearls next to a far target, eats a golden apple when hurt, and
 * swaps his shield for a totem of undying when nearly dead. He has
 * 80 HP, moves fast, hits hard, and drops his kit when killed (a dead
 * player's inventory drops, unless the keepInventory gamerule is on).</p>
 *
 * <p>Side effects to know about: joining the player list makes the
 * server broadcast "Dock joined the game" in chat, and Dock appears in
 * the tab list while he is alive. That is the price of being a real
 * player entity, and it is also how other players can see him.</p>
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
		final ServerPlayerEntity bot;
		/** The network handler registered for this bot at spawn time. */
		final ServerPlayNetworkHandler handler;
		int strafeDir = 1;
		long lastSmashMs = 0;
		long lastPearlMs = 0;
		long lastHealMs = 0;
		int bowDrawStartTick = -1;
		int lastBowShotTick = -1000;
		boolean smashing = false;

		BotState(ServerPlayerEntity bot, ServerPlayNetworkHandler handler) {
			this.bot = bot;
			this.handler = handler;
		}
	}

	/** Spawn Dock next to the player and make him fight. */
	public static ServerPlayerEntity spawn(ServerPlayerEntity player) {
		MinecraftServer server = player.getEntityWorld().getServer();
		ServerWorld world = player.getEntityWorld();

		// A fresh profile named Dock. Skin = the spawner's skin, copied
		// from their profile textures (a real player skin, not a mob).
		GameProfile profile = new GameProfile(UUID.randomUUID(), BOT_NAME);
		for (Property property : player.getGameProfile().properties().get("textures")) {
			profile.properties().put("textures", property);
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
		// place Dock next to his challenger afterwards. Teleport (not
		// refreshPositionAndAngles): a proper teleport updates the bot's
		// tracked position and the network handler, so other players
		// actually see him where he is. Same approach as Herobot's
		// BotPlayer.createFake.
		Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		double x = pos.x + Math.cos(angle) * 2.5;
		double z = pos.z + Math.sin(angle) * 2.5;
		bot.teleport(bot.getEntityWorld(), x, pos.y, z, Set.of(), player.getYaw(), 0.0f, false);

		// Stats: 40 hearts, faster, harder hits.
		bot.getAttributeInstance(EntityAttributes.MAX_HEALTH).setBaseValue(KitSpec.BOT_MAX_HEALTH);
		bot.setHealth(KitSpec.BOT_MAX_HEALTH);
		bot.getAttributeInstance(EntityAttributes.MOVEMENT_SPEED)
				.setBaseValue(KitSpec.BOT_MOVEMENT_SPEED);
		bot.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE)
				.setBaseValue(KitSpec.BOT_ATTACK_DAMAGE);

		// Same enchanted netherite kit as the player.
		equipKit(bot, world);

		BOTS.put(bot.getUuid(), new BotState(bot, bot.networkHandler));
		player.sendMessage(Text.literal("§6§lDock §r§ahas entered the fight! Good luck."), false);
		DockMod.LOGGER.info("[Dock] Spawned fake-player bot Dock for {}",
				player.getName().getString());
		return bot;
	}

	/** Hand Dock the kit: weapons in the hotbar, armour worn, rest in inventory. */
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
				// Dock never flies — the elytra in the kit is for the
				// player only, so the bot does not even carry one.
			} else {
				bot.getInventory().offerOrDrop(stack);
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
			ServerPlayerEntity bot = state == null ? null : state.bot;
			if (bot != null) {
				try {
					server.getPlayerManager().remove(bot);
				} catch (Exception e) {
					DockMod.LOGGER.warn("[Dock] PlayerManager.remove failed, discarding: {}", e.toString());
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
	private static ServerPlayerEntity nearestTarget(ServerPlayerEntity bot, MinecraftServer server) {
		ServerPlayerEntity best = null;
		double bestDist = 48.0;
		for (ServerPlayerEntity candidate : server.getPlayerManager().getPlayerList()) {
			if (candidate == bot || BOTS.containsKey(candidate.getUuid()) || !candidate.isAlive()) {
				continue;
			}
			double dist = new Vec3d(bot.getX(), bot.getY(), bot.getZ())
				.distanceTo(new Vec3d(candidate.getX(), candidate.getY(), candidate.getZ()));
			if (dist < bestDist) {
				bestDist = dist;
				best = candidate;
			}
		}
		return best;
	}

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

	/** Consume one item from the bot's inventory, if he has one. */
	private static boolean consume(ServerPlayerEntity bot, Item item) {
		ItemStack stack = findStack(bot, item);
		if (stack == null) {
			return false;
		}
		stack.decrement(1);
		// Proof of who used what: every item Dock consumes is logged with
		// his name, so in-game testing can show the player never uses
		// anything — only Dock does. See the HARD GUARD in onServerTick.
		DockMod.LOGGER.info("[Dock] Dock used {}", Registries.ITEM.getId(item));
		return true;
	}

	/** Select a hotbar slot as Dock's main hand. */
	private static void selectSlot(ServerPlayerEntity bot, int slot) {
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
	 * created in {@link #spawn}. No player-manager lookup by UUID happens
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
			ServerPlayerEntity bot = state == null ? null : state.bot;
			if (bot == null || !bot.isAlive()
					|| !entry.getKey().equals(bot.getUuid())
					|| !BOTS.containsKey(bot.getUuid())
					|| !BOT_NAME.equals(bot.getGameProfile().name())
					|| state.handler == null || bot.networkHandler != state.handler
					|| bot.networkHandler.player != bot) {
				DockMod.LOGGER.warn("[Dock] HARD GUARD: refusing to tick {} (uuid={}, name={}, handlerOk={}) — not Dock, removing entry",
						bot == null ? "null" : bot.getClass().getSimpleName(),
						bot == null ? entry.getKey() : bot.getUuid(),
						bot == null ? "?" : bot.getGameProfile().name(),
						bot != null && state != null && bot.networkHandler == state.handler);
				it.remove();
				continue;
			}
			tickBot(bot, state, server, now);
		}
	}

	private static void tickBot(ServerPlayerEntity bot, BotState state, MinecraftServer server, long now) {
		ServerPlayerEntity target = nearestTarget(bot, server);
		if (target == null) {
			// Nobody to fight: stand down.
			if (bot.isUsingItem()) {
				bot.stopUsingItem();
			}
			bot.setSprinting(false);
			return;
		}
		Vec3d botPos = new Vec3d(bot.getX(), bot.getY(), bot.getZ());
		Vec3d targetPos = new Vec3d(target.getX(), target.getY(), target.getZ());
		double dist = botPos.distanceTo(targetPos);

		// Always face the target.
		bot.lookAt(EntityAnchorArgumentType.EntityAnchor.EYES, target.getEyePos());

		// Off hand: totem when nearly dead, shield otherwise.
		if (DockBrain.shouldHoldTotem(bot.getHealth(), bot.getMaxHealth())) {
			if (!bot.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING) && findStack(bot, Items.TOTEM_OF_UNDYING) != null) {
				consume(bot, Items.TOTEM_OF_UNDYING);
				bot.equipStack(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
			}
		} else if (!bot.getOffHandStack().isOf(Items.SHIELD) && findStack(bot, Items.SHIELD) != null) {
			bot.equipStack(EquipmentSlot.OFFHAND, findStack(bot, Items.SHIELD).copy());
		}

		// Heal: golden apple when hurt.
		if (DockBrain.shouldHeal(bot.getHealth(), bot.getMaxHealth(), now, state.lastHealMs)
				&& consume(bot, Items.GOLDEN_APPLE)) {
			bot.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 1));
			bot.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 2400, 0));
			bot.heal(4.0f);
			state.lastHealMs = now;
		}

		// Gap close: ender pearl when far away.
		if (DockBrain.shouldPearl(dist, now, state.lastPearlMs) && consume(bot, Items.ENDER_PEARL)) {
			Vec3d to = targetPos.subtract(botPos).normalize();
			double x = targetPos.x - to.x * 3.0;
			double z = targetPos.z - to.z * 3.0;
			bot.teleport(bot.getEntityWorld(), x, targetPos.y + 0.5, z, Set.of(), bot.getYaw(), 0.0f, false);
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
				bot.setCurrentHand(Hand.MAIN_HAND);
				state.bowDrawStartTick = bot.age;
			} else if (bot.age - state.bowDrawStartTick >= DockBrain.BOW_DRAW_TICKS
					&& bot.age - state.lastBowShotTick >= DockBrain.BOW_SHOT_COOLDOWN_TICKS) {
				bot.stopUsingItem();
				state.lastBowShotTick = bot.age;
				state.bowDrawStartTick = -1;
			}
		} else {
			if (state.bowDrawStartTick >= 0) {
				bot.stopUsingItem();
				state.bowDrawStartTick = -1;
			}
			// Mace smash: jump on a wind charge, hit on the way down.
			if (DockBrain.shouldSmash(dist, bot.isOnGround(), now, state.lastSmashMs)
					&& consume(bot, Items.WIND_CHARGE)) {
				selectSlot(bot, SLOT_MACE);
				bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.9, bot.getVelocity().z));
				state.smashing = true;
				state.lastSmashMs = now;
			}
			if (state.smashing) {
				selectSlot(bot, SLOT_MACE);
				if (!bot.isOnGround() && bot.getVelocity().y < 0.0 && dist <= 3.5) {
					attack(bot, target);
					state.smashing = false;
				} else if (bot.isOnGround() && bot.getVelocity().y <= 0.0) {
					state.smashing = false;
				}
			} else {
				selectSlot(bot, SLOT_SWORD);
				if (dist <= 3.2) {
					attack(bot, target);
				}
			}
			// Shield up between swings, when the target is close.
			if (dist < 4.0 && !state.smashing && bot.getAttackCooldownProgress(0.5f) < 0.8f
					&& bot.getOffHandStack().isOf(Items.SHIELD) && !bot.isUsingItem()) {
				bot.setCurrentHand(Hand.OFF_HAND);
			} else if (bot.isUsingItem() && bot.getActiveItem().isOf(Items.SHIELD)
					&& (dist >= 4.0 || bot.getAttackCooldownProgress(0.5f) >= 0.8f)) {
				bot.stopUsingItem();
			}
		}

		// Movement: strafe around the target, close the gap, sprint when far.
		moveBot(bot, state, target, dist);
	}

	/** One melee swing, gated on the attack cooldown. */
	private static void attack(ServerPlayerEntity bot, PlayerEntity target) {
		if (bot.isUsingItem()) {
			bot.stopUsingItem();
		}
		if (bot.getAttackCooldownProgress(0.5f) < 0.9f) {
			return;
		}
		bot.attack(target);
	}

	/** Strafe + approach movement, applied with a collision-aware move. */
	private static void moveBot(ServerPlayerEntity bot, BotState state, ServerPlayerEntity target, double dist) {
		Vec3d to = new Vec3d(target.getX() - bot.getX(), target.getY() - bot.getY(), target.getZ() - bot.getZ());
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
		double forwardAmount = dist > 2.5 ? 1.0 : (dist < DockBrain.TOO_CLOSE_RANGE ? -0.6 : 0.0);
		boolean sprint = DockBrain.shouldSprint(dist);
		bot.setSprinting(sprint);
		double speed = sprint ? 0.28 : 0.20; // blocks per tick
		Vec3d delta = forward.multiply(forwardAmount * speed).add(strafe.multiply(0.6 * speed));
		bot.move(MovementType.SELF, delta);
		// Reference-inspired navigation (PVP Bot's BotNavigation, own
		// code): if a wall blocks the way, jump it instead of pushing
		// into it forever. Never during a mace smash — the smash has its
		// own vertical velocity.
		if (bot.horizontalCollision && bot.isOnGround() && !state.smashing) {
			bot.setVelocity(new Vec3d(bot.getVelocity().x, 0.42, bot.getVelocity().z));
		}
	}
}

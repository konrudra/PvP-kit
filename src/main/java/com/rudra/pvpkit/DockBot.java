package com.rudra.pvpkit;

import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.UUID;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.mob.HuskEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

/**
 * Dock — the fighting AI bot.
 *
 * <p>Honest design note (also in the README): Dock is <b>not</b> a fake
 * player entity. A real player-like bot needs a dedicated bot API and
 * fake-player networking. Dock is a customised {@link HuskEntity} — a
 * husk does not burn in daylight, chases the nearest player and attacks
 * in melee, can wear armour and hold a sword, and takes the same
 * enchanted netherite kit as the player. That gives a real, repeatable
 * PvP practice fight with no extra libraries.</p>
 *
 * <p>Dock is persistent (never despawns), has 80 HP (40 hearts), moves
 * faster and hits harder than a normal husk, and drops his whole kit
 * (drop chance 100%) when killed.</p>
 */
public final class DockBot {
	private DockBot() {
	}

	public static final String BOT_NAME = "Dock";

	/** UUIDs of living Dock bots, across all worlds. */
	private static final Set<UUID> BOTS = new HashSet<>();

	/** Spawn Dock next to the player and make him fight. */
	public static HuskEntity spawn(ServerPlayerEntity player) {
		ServerWorld world = player.getServerWorld();
		HuskEntity bot = EntityType.HUSK.create(world);
		if (bot == null) {
			player.sendMessage(Text.literal("§cCould not spawn Dock."), false);
			return null;
		}
		Vec3d pos = player.getPos();
		double angle = player.getRandom().nextDouble() * Math.PI * 2;
		double x = pos.x + Math.cos(angle) * 2.5;
		double z = pos.z + Math.sin(angle) * 2.5;
		bot.refreshPositionAndAngles(x, world.getTopY(), z, player.getYaw(), 0.0f);
		bot.setCustomName(Text.literal("§6§lDock"));
		bot.setCustomNameVisible(true);
		bot.setPersistent();
		bot.setCanPickUpLoot(false);

		// Stats: 40 hearts, faster, harder hits.
		bot.getAttributeInstance(EntityAttributes.GENERIC_MAX_HEALTH).setBaseValue(KitSpec.BOT_MAX_HEALTH);
		bot.setHealth(KitSpec.BOT_MAX_HEALTH);
		bot.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED)
				.setBaseValue(KitSpec.BOT_MOVEMENT_SPEED);
		bot.getAttributeInstance(EntityAttributes.GENERIC_ATTACK_DAMAGE)
				.setBaseValue(KitSpec.BOT_ATTACK_DAMAGE);

		// Same enchanted netherite kit as the player, worn and held.
		for (ItemStack stack : PvpKit.build(world)) {
			equip(bot, stack);
		}
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			bot.setEquipmentDropChance(slot, 1.0f);
		}

		world.spawnEntity(bot);
		bot.setTarget(player);
		BOTS.add(bot.getUuid());
		player.sendMessage(Text.literal("§6§lDock §r§ahas entered the fight! Good luck."), false);
		DockMod.LOGGER.info("[Dock] Spawned bot Dock for {}", player.getName().getString());
		return bot;
	}

	/** Put one kit stack in the right slot (armour worn, weapons held). */
	private static void equip(HuskEntity bot, ItemStack stack) {
		EquipmentSlot slot = bot.getPreferredEquipmentSlot(stack);
		if (slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) {
			// Keep the netherite sword in the main hand; shield in the off hand.
			if (slot == EquipmentSlot.MAINHAND && stack.isOf(net.minecraft.item.Items.NETHERITE_SWORD)) {
				bot.equipStack(EquipmentSlot.MAINHAND, stack);
			} else if (slot == EquipmentSlot.OFFHAND && stack.isOf(net.minecraft.item.Items.SHIELD)) {
				bot.equipStack(EquipmentSlot.OFFHAND, stack);
			}
			// Other weapons (axe, mace, bow) and totems stay out of his hands.
			return;
		}
		if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
			bot.equipStack(slot, stack);
		}
	}

	/** Remove every living Dock bot. Returns how many were removed. */
	public static int removeAll(MinecraftServer server) {
		int removed = 0;
		for (ServerWorld world : server.getWorlds()) {
			for (UUID uuid : Set.copyOf(BOTS)) {
				if (world.getEntity(uuid) instanceof HuskEntity bot) {
					bot.discard();
					BOTS.remove(uuid);
					removed++;
				}
			}
		}
		BOTS.clear();
		return removed;
	}

	/** Count living Dock bots. */
	public static int count(MinecraftServer server) {
		int n = 0;
		for (ServerWorld world : server.getWorlds()) {
			for (UUID uuid : BOTS) {
				if (world.getEntity(uuid) instanceof HuskEntity bot && bot.isAlive()) {
					n++;
				}
			}
		}
		return n;
	}

	/**
	 * Called every server tick (END_SERVER_TICK). Keeps Dock aggressive:
	 * re-targets the nearest player if his target is gone, and gives him a
	 * small leap towards a nearby target so he strafes / closes distance
	 * instead of standing still.
	 */
	public static void onServerTick(MinecraftServer server) {
		if (BOTS.isEmpty()) {
			return;
		}
		for (ServerWorld world : server.getWorlds()) {
			Iterator<UUID> it = BOTS.iterator();
			while (it.hasNext()) {
				UUID uuid = it.next();
				if (!(world.getEntity(uuid) instanceof HuskEntity bot)) {
					continue;
				}
				if (!bot.isAlive()) {
					it.remove();
					continue;
				}
				if (bot.getTarget() == null || !bot.getTarget().isAlive()) {
					PlayerEntity nearest = world.getClosestPlayer(bot, 32.0);
					if (nearest != null) {
						bot.setTarget(nearest);
					}
				}
				if (bot.getTarget() != null && bot.isOnGround() && bot.age % 20 == 0) {
					Vec3d to = bot.getTarget().getPos().subtract(bot.getPos());
					double dist = to.length();
					if (dist > 2.0 && dist < 12.0) {
						Vec3d dir = to.normalize();
						bot.setVelocity(bot.getVelocity().add(dir.x * 0.35, 0.35, dir.z * 0.35));
						bot.velocityModified = true;
					}
				}
			}
		}
		// Drop UUIDs whose bot no longer exists in any world.
		BOTS.removeIf(uuid -> {
			for (ServerWorld world : server.getWorlds()) {
				if (world.getEntity(uuid) != null) {
					return false;
				}
			}
			return true;
		});
	}

	/** Box helper kept for future targeting tweaks. */
	@SuppressWarnings("unused")
	private static Box around(Vec3d pos, double radius) {
		return new Box(pos.x - radius, pos.y - radius, pos.z - radius,
				pos.x + radius, pos.y + radius, pos.z + radius);
	}
}

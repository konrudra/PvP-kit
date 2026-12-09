package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.world.GameRules;

/**
 * Player inventory auto-restore (user request, fix round 2):
 * "Meri inventory, jo mere paas hai, uske items automatically
 * restore hote rahe" — the player's kit restores itself, so practice
 * never stops.
 *
 * <p>Two mechanisms, both automatic — the player does nothing:</p>
 * <ul>
 *   <li><b>Respawn restore:</b> when a real player dies, their
 *       inventory is snapshotted (on death, and once a second while
 *       they fight in the arena, so the snapshot is fresh even if the
 *       death event runs after the drop). On respawn they get the
 *       snapshot back. If keepInventory is on, vanilla already keeps
 *       everything, so we stay out of the way. If there is no snapshot
 *       but they died in/near the arena, they get the standard kit
 *       instead — arena practice never stops.</li>
 *   <li><b>In-arena refill:</b> once a second, any real player
 *       fighting in/near the arena who carries the kit (netherite
 *       sword in the inventory, or netherite armour worn) has their
 *       kit consumables topped back up to full kit counts (pearls,
 *       apples, arrows, wind charges, cobwebs, XP bottles, totems,
 *       splash potions). Weapons, armour and tools are never refilled
 *       — if the player loses those, /pvpkit gives the kit back.</li>
 * </ul>
 *
 * <p>Scope guard: this touches ONLY real players (never Dok bots),
 * and the refill only runs inside/near the arena. It never makes the
 * player act — no movement, no item use, no attacks — it only manages
 * inventory the user explicitly asked to keep restored.</p>
 */
public final class DockRestore {
	private DockRestore() {
	}

	/** Latest inventory snapshot per real player, by UUID. */
	private static final Map<UUID, List<ItemStack>> SNAPSHOTS = new HashMap<>();
	/** Whether that player's last snapshot was taken in/near the arena. */
	private static final Map<UUID, Boolean> SNAPSHOT_IN_ARENA = new HashMap<>();

	// 1.21.6+: PlayerInventory.main/armor/offHand are private, so
	// access slots by index (getStack/setStack): 0–35 main (0–8
	// hotbar, 9–35 inventory), 36–39 armour, 40 offhand.
	/** First armour slot index. */
	private static final int ARMOR_START = 36;
	/** Offhand slot index. */
	private static final int OFFHAND_SLOT = 40;

	/** One snapshot: every main/armour/offhand stack, copied, in slot order. */
	private static List<ItemStack> snapshot(ServerPlayerEntity player) {
		List<ItemStack> out = new ArrayList<>();
		for (int slot = 0; slot < player.getInventory().size(); slot++) {
			out.add(player.getInventory().getStack(slot).copy());
		}
		return out;
	}

	/** True when the snapshot holds anything at all. */
	private static boolean nonEmpty(List<ItemStack> snapshot) {
		for (ItemStack stack : snapshot) {
			if (!stack.isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** True when this player carries the kit (sword or netherite armour). */
	private static boolean hasKit(ServerPlayerEntity player) {
		for (int slot = 0; slot < ARMOR_START; slot++) {
			ItemStack stack = player.getInventory().getStack(slot);
			if (!stack.isEmpty() && stack.isOf(Items.NETHERITE_SWORD)) {
				return true;
			}
		}
		for (int slot = ARMOR_START; slot < OFFHAND_SLOT; slot++) {
			ItemStack stack = player.getInventory().getStack(slot);
			if (!stack.isEmpty() && (stack.isOf(Items.NETHERITE_HELMET)
					|| stack.isOf(Items.NETHERITE_CHESTPLATE)
					|| stack.isOf(Items.NETHERITE_LEGGINGS)
					|| stack.isOf(Items.NETHERITE_BOOTS))) {
				return true;
			}
		}
		return false;
	}

	/** Count of an item across main + offhand (armour excluded). */
	private static int countItem(ServerPlayerEntity player, net.minecraft.item.Item item) {
		int n = 0;
		for (int slot = 0; slot < ARMOR_START; slot++) {
			ItemStack stack = player.getInventory().getStack(slot);
			if (!stack.isEmpty() && stack.isOf(item)) {
				n += stack.getCount();
			}
		}
		ItemStack offhand = player.getInventory().getStack(OFFHAND_SLOT);
		if (!offhand.isEmpty() && offhand.isOf(item)) {
			n += offhand.getCount();
		}
		return n;
	}

	/** Count of a splash potion type across main + offhand. */
	private static int countSplashPotion(ServerPlayerEntity player, String potionId) {
		int n = 0;
		for (int slot = 0; slot < ARMOR_START; slot++) {
			n += splashCount(player.getInventory().getStack(slot), potionId);
		}
		n += splashCount(player.getInventory().getStack(OFFHAND_SLOT), potionId);
		return n;
	}

	private static int splashCount(ItemStack stack, String potionId) {
		if (stack.isEmpty() || !stack.isOf(Items.SPLASH_POTION)) {
			return 0;
		}
		PotionContentsComponent contents = stack.get(DataComponentTypes.POTION_CONTENTS);
		if (contents == null || contents.potion().isEmpty()) {
			return 0;
		}
		Identifier id = Registries.POTION.getId(contents.potion().get().value());
		return id != null && potionId.equals(id.toString()) ? stack.getCount() : 0;
	}

	/** Register the death/respawn hooks and the refill tick. Call once from DockMod. */
	public static void register() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayerEntity player && !DockBot.isBot(player.getUuid())) {
				List<ItemStack> snap = snapshot(player);
				if (nonEmpty(snap)) {
					SNAPSHOTS.put(player.getUuid(), snap);
					SNAPSHOT_IN_ARENA.put(player.getUuid(),
							DockArena.isNearProtected(player.getBlockPos(), 2));
					DockMod.LOGGER.info("[Dok] Snapshotted {}'s inventory on death ({} stacks)",
							player.getName().getString(), snap.size());
				}
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (alive || DockBot.isBot(newPlayer.getUuid())) {
				return;
			}
			restoreOnRespawn(newPlayer);
		});
		ServerTickEvents.END_SERVER_TICK.register(DockRestore::tick);
	}

	/** Give the respawning player their snapshot back (or the kit, if they died in the arena). */
	private static void restoreOnRespawn(ServerPlayerEntity player) {
		ServerWorld world = player.getWorld();
		if (world.getGameRules().getBoolean(GameRules.KEEP_INVENTORY)) {
			// Vanilla already kept everything — stay out of the way.
			SNAPSHOTS.remove(player.getUuid());
			SNAPSHOT_IN_ARENA.remove(player.getUuid());
			return;
		}
		List<ItemStack> snap = SNAPSHOTS.remove(player.getUuid());
		boolean diedInArena = Boolean.TRUE.equals(SNAPSHOT_IN_ARENA.remove(player.getUuid()));
		if (snap != null && nonEmpty(snap)) {
			// Restore the snapshot: every slot back in slot order
			// (main, then armour, then offhand).
			for (int slot = 0; slot < player.getInventory().size() && slot < snap.size(); slot++) {
				player.getInventory().setStack(slot, snap.get(slot).copy());
			}
			player.sendMessage(net.minecraft.text.Text.literal(
					"§6§lPvP BOT §r§a— your inventory was restored automatically. Keep fighting!"), false);
			DockMod.LOGGER.info("[Dok] Restored {}'s inventory on respawn", player.getName().getString());
			return;
		}
		if (diedInArena) {
			// No snapshot, but they died practising — hand them the kit.
			PvpKit.giveNow(player);
			player.sendMessage(net.minecraft.text.Text.literal(
					"§6§lPvP BOT §r§a— fresh kit given on respawn. Keep fighting!"), false);
		}
	}

	/** Once a second: fresh arena snapshots + kit-consumable refills. Runs on END_SERVER_TICK. */
	private static void tick(MinecraftServer server) {
		if (server.getTicks() % 20 != 0) {
			return;
		}
		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (player == null || !player.isAlive() || DockBot.isBot(player.getUuid())) {
				continue;
			}
			boolean inArena = DockArena.isNearProtected(player.getBlockPos(), 2);
			if (!inArena || !hasKit(player)) {
				continue;
			}
			// Fresh snapshot while fighting, so a death right after is restored exactly.
			List<ItemStack> snap = snapshot(player);
			if (nonEmpty(snap)) {
				SNAPSHOTS.put(player.getUuid(), snap);
				SNAPSHOT_IN_ARENA.put(player.getUuid(), true);
			}
			refill(player);
		}
	}

	/** Top kit consumables back up to full kit counts (never above). */
	private static void refill(ServerPlayerEntity player) {
		for (KitSpec.Entry entry : KitSpec.REFILLABLE) {
			String id = entry.itemId();
			int want = entry.count();
			int have;
			boolean isPotion = id.startsWith("minecraft:strong_");
			if (isPotion) {
				have = countSplashPotion(player, id);
			} else {
				net.minecraft.item.Item item = Registries.ITEM.get(Identifier.of(id));
				have = countItem(player, item);
			}
			if (have >= want) {
				continue;
			}
			int missing = want - have;
			if (isPotion) {
				player.getInventory().offerOrDrop(
						PvpKit.splashPotion(player.getWorld(), id, missing));
			} else {
				net.minecraft.item.Item item = Registries.ITEM.get(Identifier.of(id));
				player.getInventory().offerOrDrop(new ItemStack(item, missing));
			}
		}
	}
}

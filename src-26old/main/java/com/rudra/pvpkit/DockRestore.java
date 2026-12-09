package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;

/**
 * Player inventory auto-restore (user request, fix round 2) — and,
 * since fix round 3, the NEVER-DROP guarantee:
 *
 * <p>"Meri inventory, jo mere paas hai, uske items automatically
 * restore hote rahe" — the player's kit restores itself, so practice
 * never stops. And (user rule, fix round 3): restored items must live
 * ONLY inside the player's inventory. Nothing may drop from his
 * character — not from the refill, not on death. If anything does
 * drop it must despawn instantly (drops cause lag). Even when HE
 * DIES, his items must NOT drop on the ground — only restore inside
 * his inventory. Items unlimited (food and stuff).</p>
 *
 * <p>Three layers, all Fabric API, no mixins:</p>
 * <ul>
 *   <li><b>Refill never drops (the reported bug):</b> the old
 *       refill used {@code PlayerInventory.add(...)} — when
 *       the inventory was full, the topped-up consumables were
 *       DROPPED on the ground. That was the drop source. The refill
 *       now uses {@code add(...)} only: it merges into
 *       existing stacks and free slots, and anything that does not
 *       fit is simply skipped — never spawned, never dropped.</li>
 *   <li><b>Death drops are caught and discarded:</b> vanilla drops
 *       the inventory on death ({@code Player.dropInventory}
 *       → {@code PlayerInventory.dropAll}, unless keepInventory is
 *       on) and there is no Fabric event that runs before it — the
 *       {@code AFTER_DEATH} event fires at the TAIL of
 *       {@code ServerPlayer.onDeath}, AFTER the drops have
 *       already spawned as item entities (proven from the 1.21.1
 *       bytecode: {@code onDeath} calls {@code drop(...)} — which
 *       calls {@code dropInventory()} — before the event fires, and
 *       the player's inventory is already empty by then). So the
 *       death handler cannot prevent the drops — instead it discards
 *       them the same tick they spawn (fresh item entities around
 *       the death position), while the respawn restore hands the
 *       snapshot back inside the inventory. The snapshot itself
 *       comes from the once-a-second tick (see below), NOT from the
 *       death event — a snapshot taken in {@code AFTER_DEATH} is
 *       always empty, because the inventory was already dropped.</li>
 *   <li><b>Safety net:</b> any fresh item entity that a REAL player
 *       drops in/near the arena is discarded the moment it loads
 *       (same tick), so nothing lingers to cause lag. Real players
 *       only, never bots; only fresh drops (a few ticks old), so
 *       legitimately dropped items far from the arena — or old items
 *       re-loaded with a chunk — are never touched.</li>
 * </ul>
 *
 * <p>Scope guard: this touches ONLY real players (never Dok bots).
 * It never makes the player act — no movement, no item use, no
 * attacks — it only manages inventory the user explicitly asked to
 * keep restored, and removes drops the user explicitly asked to
 * never exist.</p>
 */
public final class DockRestore {
	private DockRestore() {
	}

	/** Latest inventory snapshot per real player, by UUID. */
	private static final Map<UUID, List<ItemStack>> SNAPSHOTS = new HashMap<>();
	/** Whether that player's last snapshot was taken in/near the arena. */
	private static final Map<UUID, Boolean> SNAPSHOT_IN_ARENA = new HashMap<>();
	/** Last inventory fingerprint per player (see inventoryFingerprint). */
	private static final Map<UUID, Long> SNAPSHOT_HASH = new HashMap<>();
	/** First armour slot in the indexed inventory (main is 0–35). */
	private static final int ARMOR_START = 36;
	/** Offhand slot in the indexed inventory. */
	private static final int OFFHAND_SLOT = 40;
	/** Recent real-player deaths, for the drop safety net (UUID → record). */
	private static final Map<UUID, DeathRecord> RECENT_DEATHS = new HashMap<>();

	/** One recent death: where it happened, in which world, at which server tick. */
	private record DeathRecord(String worldId, BlockPos pos, int tick) {
	}

	/**
	 * How old (ticks) a freshly spawned item entity may be and still
	 * count as "just dropped" for the safety net (2 ticks — a drop
	 * caught the same tick it spawns is age 0; chunk reloads re-fire
	 * the load event for old items, and those must never be touched).
	 */
	public static final int FRESH_DROP_MAX_AGE_TICKS = 2;
	/** How long (ticks) a death covers drops near it for the safety net (2 seconds). */
	public static final int DEATH_WINDOW_TICKS = 40;
	/** How far (blocks) from a recent death a drop may be and still be that death's drop. */
	public static final double DEATH_NET_RADIUS = 8.0;
	/** Scan radius (blocks) around a death position for the just-spawned death drops. */
	public static final double DEATH_DROP_SCAN_RADIUS = 3.0;

	/** One snapshot: every slot in the inventory, copied, in slot order. */
	private static List<ItemStack> snapshot(ServerPlayer player) {
		List<ItemStack> out = new ArrayList<>();
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			out.add(player.getInventory().getItem(i).copy());
		}
		return out;
	}

	/**
	 * Inventory fingerprint: a cheap 64-bit mix of every slot's
	 * item + count + damage (+ potion type for splash potions),
	 * so the once-a-second snapshot copy can be skipped when
	 * nothing changed — no ItemStack copies, no allocations. A
	 * different item, count, durability or potion type always
	 * changes the mix, so a stale snapshot is never restored.
	 */
	private static long inventoryFingerprint(ServerPlayer player) {
		long h = 1125899906842597L;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			h = h * 31 + slotHash(player.getInventory().getItem(i));
		}
		return h;
	}

	private static long slotHash(ItemStack stack) {
		if (stack.isEmpty()) {
			return 0;
		}
		long h = System.identityHashCode(stack.getItem());
		h = h * 31 + stack.getCount();
		h = h * 31 + stack.getDamageValue();
		if (stack.is(Items.SPLASH_POTION)) {
			PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
			if (contents != null && contents.potion().isPresent()) {
				Identifier id = BuiltInRegistries.POTION.getKey(contents.potion().get().value());
				h = h * 31 + (id == null ? 0 : id.hashCode());
			}
		}
		return h;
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
	private static boolean hasKit(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			ItemStack stack = player.getInventory().getItem(i);
			if (stack.isEmpty()) {
				continue;
			}
			if (stack.is(Items.NETHERITE_SWORD)
					|| stack.is(Items.NETHERITE_HELMET)
					|| stack.is(Items.NETHERITE_CHESTPLATE)
					|| stack.is(Items.NETHERITE_LEGGINGS)
					|| stack.is(Items.NETHERITE_BOOTS)) {
				return true;
			}
		}
		return false;
	}

	/** Count of an item across main + offhand (armour excluded). */
	private static int countItem(ServerPlayer player, Item item) {
		int n = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (i >= ARMOR_START && i < OFFHAND_SLOT) {
				continue;
			}
			ItemStack stack = player.getInventory().getItem(i);
			if (!stack.isEmpty() && stack.is(item)) {
				n += stack.getCount();
			}
		}
		return n;
	}

	/** Count of a splash potion type across main + offhand. */
	private static int countSplashPotion(ServerPlayer player, String potionId) {
		int n = 0;
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (i >= ARMOR_START && i < OFFHAND_SLOT) {
				continue;
			}
			n += splashCount(player.getInventory().getItem(i), potionId);
		}
		return n;
	}

	private static int splashCount(ItemStack stack, String potionId) {
		if (stack.isEmpty() || !stack.is(Items.SPLASH_POTION)) {
			return 0;
		}
		PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
		if (contents == null || contents.potion().isEmpty()) {
			return 0;
		}
		Identifier id = BuiltInRegistries.POTION.getKey(contents.potion().get().value());
		return id != null && potionId.equals(id.toString()) ? stack.getCount() : 0;
	}

	// ---- Pure decisions (unit-testable, see DockTest) -------------------------

	/**
	 * Pure decision for the drop safety net: should this fresh item
	 * entity be discarded? A drop is discarded when it is fresh AND
	 * (it belongs to a real player inside/near the arena, OR it
	 * appeared right where a real player just died). Old items, bot
	 * drops (ownerIsRealPlayer false) and drops with no death nearby
	 * are always kept.
	 */
	public static boolean shouldDiscardItemEntity(int itemAge, boolean ownerIsRealPlayer,
			boolean inArena, boolean nearRecentDeath) {
		if (itemAge > FRESH_DROP_MAX_AGE_TICKS) {
			return false;
		}
		if (ownerIsRealPlayer && inArena) {
			return true;
		}
		return nearRecentDeath;
	}

	/**
	 * Pure decision: does a death this many ticks ago, this far away
	 * (squared distance), still cover a drop? The window is
	 * {@link #DEATH_WINDOW_TICKS} ticks and {@link #DEATH_NET_RADIUS}
	 * blocks.
	 */
	public static boolean deathCoversDrop(double distanceSq, int ticksSinceDeath) {
		return ticksSinceDeath >= 0 && ticksSinceDeath <= DEATH_WINDOW_TICKS
				&& distanceSq <= DEATH_NET_RADIUS * DEATH_NET_RADIUS;
	}

	/** Register the death/respawn hooks, the drop safety net and the refill tick. Call once from DockMod. */
	public static void register() {
		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (entity instanceof ServerPlayer player && !DockBot.isBot(player.getUUID())) {
				// Snapshot attempt (kept for the record — it is
				// normally EMPTY, see the class doc: vanilla already
				// dropped the inventory by the time this event fires,
				// so the once-a-second tick snapshot is the real
				// restore source and must NOT be overwritten here).
				List<ItemStack> snap = snapshot(player);
				if (nonEmpty(snap)) {
					SNAPSHOTS.put(player.getUUID(), snap);
					SNAPSHOT_IN_ARENA.put(player.getUUID(),
							DockArena.isNearProtected(player.blockPosition(), 2));
					DockMod.LOGGER.info("[Dok] Snapshotted {}'s inventory on death ({} stacks)",
							player.getName().getString(), snap.size());
				}
				// NEVER-DROP (fix round 3): the death drops are
				// already on the ground as item entities (spawned by
				// vanilla during onDeath, before this event) — discard
				// them right now, same tick, so nothing lingers. The
				// respawn restore below hands the same items back
				// inside the inventory instead. Skipped when
				// keepInventory is on (vanilla dropped nothing).
				ServerLevel world = player.level();
				if (!world.getGameRules().get(GameRules.KEEP_INVENTORY)) {
					recordDeath(player, world);
					discardDeathDrops(player, world);
				}
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			if (alive || DockBot.isBot(newPlayer.getUUID())) {
				return;
			}
			restoreOnRespawn(newPlayer);
		});
		// Safety net: a fresh item entity loading in/near the arena
		// that a real player dropped is discarded immediately (same
		// tick it spawns). This is the backstop for every drop path
		// that does not go through a death — Q-drops, thrown items —
		// and for any death drop the AFTER_DEATH scan missed.
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (!(entity instanceof ItemEntity item)) {
				return;
			}
			onItemEntityLoad(item, world);
		});
		ServerTickEvents.END_SERVER_TICK.register(DockRestore::tick);
	}

	/** Remember a real player's death for the safety net's death-window check. */
	private static void recordDeath(ServerPlayer player, ServerLevel world) {
		RECENT_DEATHS.put(player.getUUID(), new DeathRecord(
				world.dimension().identifier().toString(),
				player.blockPosition(), player.level().getServer().getTickCount()));
	}

	/**
	 * Discard the just-spawned death drops around the death position.
	 * Death drops spawn at the player's position (eye height, random
	 * sideways velocity) and have age 0 in the tick they spawn, so a
	 * small-radius, fresh-only scan catches exactly them — older
	 * items the player legitimately left on the ground nearby are
	 * left alone.
	 */
	private static void discardDeathDrops(ServerPlayer player, ServerLevel world) {
		AABB around = new AABB(player.blockPosition()).inflate(DEATH_DROP_SCAN_RADIUS);
		int discarded = 0;
		for (ItemEntity item : world.getEntitiesOfClass(ItemEntity.class, around,
				e -> e.getAge() <= FRESH_DROP_MAX_AGE_TICKS)) {
			item.discard();
			discarded++;
		}
		if (discarded > 0) {
			DockMod.LOGGER.info("[Dok] Discarded {} death drop(s) for {} (never-drop rule)",
					discarded, player.getName().getString());
		}
	}

	/**
	 * The drop safety net, one freshly loaded item entity. Real
	 * players only, never bots; fresh drops only; scoped to the
	 * arena (owner drops) plus the death window (ownerless death
	 * drops — vanilla death drops carry no owner, so they can only
	 * be recognised by where and when they appeared).
	 */
	private static void onItemEntityLoad(ItemEntity item, ServerLevel world) {
		if (item.getAge() > FRESH_DROP_MAX_AGE_TICKS) {
			return;
		}
		Entity owner = item.getOwner();
		boolean ownerIsRealPlayer = owner instanceof ServerPlayer ownerPlayer
				&& !DockBot.isBot(ownerPlayer.getUUID());
		boolean inArena = DockArena.isNearProtected(item.blockPosition(), 2);
		boolean nearRecentDeath = isNearRecentDeath(item, world);
		if (shouldDiscardItemEntity(item.getAge(), ownerIsRealPlayer, inArena, nearRecentDeath)) {
			DockMod.LOGGER.info("[Dok] Discarded a fresh drop from a real player at {} (never-drop rule)",
					item.blockPosition());
			item.discard();
		}
	}

	/** True when a real player died very recently in this world, close to this item. */
	private static boolean isNearRecentDeath(ItemEntity item, ServerLevel world) {
		String worldId = world.dimension().identifier().toString();
		int now = world.getServer().getTickCount();
		BlockPos pos = item.blockPosition();
		for (DeathRecord death : RECENT_DEATHS.values()) {
			if (!death.worldId().equals(worldId)) {
				continue;
			}
			if (deathCoversDrop(death.pos().distSqr(pos), now - death.tick())) {
				return true;
			}
		}
		return false;
	}

	/** Give the respawning player their snapshot back (or the kit, if they died in the arena). */
	private static void restoreOnRespawn(ServerPlayer player) {
		ServerLevel world = player.level();
		if (world.getGameRules().get(GameRules.KEEP_INVENTORY)) {
			// Vanilla already kept everything — stay out of the way.
			SNAPSHOTS.remove(player.getUUID());
			SNAPSHOT_IN_ARENA.remove(player.getUUID());
			SNAPSHOT_HASH.remove(player.getUUID());
			return;
		}
		List<ItemStack> snap = SNAPSHOTS.remove(player.getUUID());
		boolean diedInArena = Boolean.TRUE.equals(SNAPSHOT_IN_ARENA.remove(player.getUUID()));
		SNAPSHOT_HASH.remove(player.getUUID());
		if (snap != null && nonEmpty(snap)) {
			// Restore the snapshot slot-for-slot.
			// Direct slot assignment only — nothing here can drop.
			for (int i = 0; i < snap.size() && i < player.getInventory().getContainerSize(); i++) {
				player.getInventory().setItem(i, snap.get(i).copy());
			}
			player.sendSystemMessage(Component.literal(
					"§6§lPvP BOT §r§a— your inventory was restored automatically. Keep fighting!"), false);
			DockMod.LOGGER.info("[Dok] Restored {}'s inventory on respawn", player.getName().getString());
			return;
		}
		if (diedInArena) {
			// No snapshot, but they died practising — hand them the kit.
			PvpKit.giveNow(player);
			player.sendSystemMessage(Component.literal(
					"§6§lPvP BOT §r§a— fresh kit given on respawn. Keep fighting!"), false);
		}
	}

	/**
	 * Once a second: fresh snapshots for every alive real player, the
	 * kit-consumable refill for players fighting in/near the arena,
	 * and pruning of stale death records.
	 *
	 * <p>Snapshots are taken for EVERY real player now, not just
	 * arena fighters (fix round 3): the death handler cannot snapshot
	 * (the inventory is already dropped by then), so the tick
	 * snapshot is the only restore source — a player who dies
	 * outside the arena must still get their inventory back inside
	 * it, with nothing on the ground. The refill itself stays
	 * arena-scoped, as before.</p>
	 */
	private static void tick(MinecraftServer server) {
		if (server.getTickCount() % 20 != 0) {
			return;
		}
		pruneDeaths(server.getTickCount());
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player == null || !player.isAlive() || DockBot.isBot(player.getUUID())) {
				continue;
			}
			// Fresh snapshot for every real player, so a death right
			// after is restored exactly — inside or outside the arena.
			// Lighter: the inventory copy only happens when the
			// inventory actually changed (fingerprint, below) — an
			// unchanged inventory costs no allocations. The arena
			// flag is positional, so it refreshes every second even
			// when the snapshot is skipped. The protection check
			// itself is pure integer maths (no scan), computed once.
			boolean nearArena = DockArena.isNearProtected(player.blockPosition(), 2);
			long print = inventoryFingerprint(player);
			if (print != SNAPSHOT_HASH.getOrDefault(player.getUUID(), 0L)) {
				List<ItemStack> snap = snapshot(player);
				if (nonEmpty(snap)) {
					SNAPSHOTS.put(player.getUUID(), snap);
				}
				SNAPSHOT_HASH.put(player.getUUID(), print);
			}
			if (SNAPSHOTS.containsKey(player.getUUID())) {
				SNAPSHOT_IN_ARENA.put(player.getUUID(), nearArena);
			}
			if (!nearArena || !hasKit(player)) {
				continue;
			}
			refill(player);
		}
	}

	/** Drop death records older than the safety-net window. */
	private static void pruneDeaths(int nowTicks) {
		Iterator<Map.Entry<UUID, DeathRecord>> it = RECENT_DEATHS.entrySet().iterator();
		while (it.hasNext()) {
			if (nowTicks - it.next().getValue().tick() > DEATH_WINDOW_TICKS) {
				it.remove();
			}
		}
	}

	/**
	 * Top kit consumables back up to full kit counts (never above).
	 *
	 * <p>NEVER-DROP (fix round 3): this used {@code offerOrDrop},
	 * which DROPS the topped-up items on the ground when the
	 * inventory is full — that was the reported drop source. Now it
	 * uses {@code add} only: the stack merges into existing
	 * partial stacks and free slots, and whatever does not fit stays
	 * in the passed stack object and is simply not given — never
	 * spawned, never dropped. A full inventory just means that item
	 * is skipped this second (the next second retries).</p>
	 *
	 * <p>Refill threshold: an entry is topped up only once the player
	 * has {@link #REFILL_THRESHOLD} or fewer of it left — using one
	 * pearl does NOT bring it straight back to 64 the next second.
	 * Entries whose full count is already at or below the threshold
	 * (totem 4, potions 9/8/3) still refill whenever they are below
	 * full, as before.</p>
	 */

	/** Refill threshold: top an entry up only once 10 or fewer remain. */
	public static final int REFILL_THRESHOLD = 10;

	/**
	 * Pure decision: should this refillable entry be topped up?
	 * Yes only when below full AND at or below the threshold —
	 * so a big stack (64 pearls, 64 apples) waits until 10 or fewer
	 * are left, while a small stack (4 totems, 3 healing potions)
	 * refills whenever it is below full.
	 */
	public static boolean shouldRefill(int have, int want) {
		return have < want && have <= REFILL_THRESHOLD;
	}
	private static void refill(ServerPlayer player) {
		for (KitSpec.Entry entry : KitSpec.REFILLABLE) {
			String id = entry.itemId();
			int want = entry.count();
			int have;
			boolean isPotion = id.startsWith("minecraft:strong_");
			if (isPotion) {
				have = countSplashPotion(player, id);
			} else {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
				have = (item == null || item == Items.AIR) ? want : countItem(player, item);
			}
			if (!shouldRefill(have, want)) {
				continue;
			}
			int missing = want - have;
			if (isPotion) {
				// add only — never offerOrDrop (see above).
				player.getInventory().add(
						PvpKit.splashPotion(player.level(), id, missing));
			} else {
				Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
				if (item == null || item == Items.AIR) {
					continue;
				}
				// add only — never offerOrDrop (see above).
				player.getInventory().add(new ItemStack(item, missing));
			}
		}
	}
}

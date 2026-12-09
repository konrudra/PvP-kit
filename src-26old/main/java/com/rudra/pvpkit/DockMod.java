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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.entity.projectile.hurtingprojectile.WitherSkull;
import net.minecraft.world.entity.vehicle.minecart.MinecartTNT;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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

	/**
	 * Pure decision for the UseBlockCallback: the margin (blocks past
	 * the protection circle) inside which using this item is blocked,
	 * or -1 when the item is harmless near the arena. Blast items get
	 * {@link DockArena#BLAST_MARGIN} (an end crystal's blast reaches
	 * ~6 blocks, so 8 is safe); fire / lava / piston items get
	 * {@link DockArena#FIRE_MARGIN}. Beds only count as blast items
	 * where they explode (Nether / End). Everything else — stone,
	 * cobwebs (the PLAYER may place those; Dok never does anymore —
	 * fix round 3), food — is allowed, so
	 * normal building and fighting near the arena still work.
	 */
	public static int blockUseMargin(String itemId, boolean bedExplodes) {
		if (itemId == null) {
			return -1;
		}
		switch (itemId) {
			case "minecraft:tnt":
			case "minecraft:end_crystal":
			case "minecraft:respawn_anchor":
			case "minecraft:tnt_minecart":
				return DockArena.BLAST_MARGIN;
			case "minecraft:flint_and_steel":
			case "minecraft:fire_charge":
			case "minecraft:lava_bucket":
			case "minecraft:piston":
			case "minecraft:sticky_piston":
				return DockArena.FIRE_MARGIN;
			default:
				if (bedExplodes && itemId.endsWith("_bed")) {
					return DockArena.BLAST_MARGIN;
				}
				return -1;
		}
	}

	@Override
	public void onInitialize() {
		CommandRegistrationCallback.EVENT.register(
				(dispatcher, registryAccess, environment) -> DockCommands.register(dispatcher));
		ServerTickEvents.END_SERVER_TICK.register(DockBot::onServerTick);
		// Player inventory auto-restore: death snapshots, respawn
		// restore, and the in-arena kit refill (see DockRestore).
		DockRestore.register();
		// NO auto-spawn: bots NEVER come back on server start. The old
		// bot persistence (config/pvpkit/bots.json + scheduleRestore)
		// resurrected bots in every fresh world, so it was removed —
		// bots spawn ONLY on the user's command (/dock spawn, /dock npc,
		// or right-clicking the spawn NPC).
		// Arena protection survives a restart too: the arena location
		// is saved to config/pvpkit/arena.json on build and reloaded
		// here, so the stadium is protected again as soon as the
		// world opens (before this, a restart left every arena block
		// breakable).
		ServerLifecycleEvents.SERVER_STARTED.register(DockArena::restoreState);
		// Click-to-spawn NPC: right-clicking him spawns one bot, and
		// the trade UI never opens (SUCCESS consumes the interaction).
		// Server-side only — a vanilla client needs no mod for this.
		UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (!world.isClientSide() && DockBot.isSpawnNpc(entity)
					&& player instanceof net.minecraft.server.level.ServerPlayer spawner) {
				DockBot.spawnForClick(spawner);
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
		// Arena protection: NOT ONE block of the arena may break.
		// Only /dock arena remove can clear it.
		//
		// The old protection had real gaps (found by audit — the
		// break-guard geometry itself covered the old structure, so
		// the reported breakage came from these paths instead):
		//  1. Explosions nobody handled: end crystals (power 6, the
		//     biggest placeable blast) were never discarded, and
		//     respawn anchors and beds explode with NO entity at all,
		//     so discarding entities could never stop them. A crystal
		//     or anchor used just outside the arena still craters
		//     arena blocks inside it — including Dok's own crystal /
		//     anchor attacks when the target stands near the wall.
		//  2. TNT minecarts (MinecartTNT, not PrimedTnt), ghast
		//     fireballs, wither skulls and the wither itself were
		//     never discarded either.
		//  3. Pistons could push / pull arena blocks (the sand floor
		//     is pushable) — placing a piston was never blocked.
		//  4. Fire and lava were barely blocked (flint & steel only
		//     within 2 blocks, lava bucket not at all) — and the
		//     red/white wool seating is flammable.
		//  5. Endermen can pick up the sand floor blocks.
		//  6. Protection lived only in memory: after a server/world
		//     restart the arena still stood in the world but nothing
		//     protected it. Now the location is saved to
		//     config/pvpkit/arena.json and restored on start.
		//  7. Protection never checked the dimension: a check made
		//     for the overworld arena also matched the same coords
		//     in the Nether / End. Every handler below now requires
		//     the arena's own world first.
		// Every gap is closed below; the pure decisions live in
		// blockUseMargin() so the unit tests can check them.
		PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) ->
				!DockArena.isArenaWorld(world) || !DockArena.isProtected(pos));
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) ->
				DockArena.isArenaWorld(world) && DockArena.isProtected(pos)
						? InteractionResult.FAIL : InteractionResult.PASS);
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (!DockArena.isArenaWorld(world)) {
				return InteractionResult.PASS;
			}
			// Beds and respawn anchors explode when the PLACED block
			// is used, not when the item is held — check the target
			// block too. Beds only explode in the Nether / End.
			boolean bedExplodes = world.dimension() == Level.NETHER
					|| world.dimension() == Level.END;
			BlockState targetState = world.getBlockState(hitResult.getBlockPos());
			if (bedExplodes && targetState.getBlock() instanceof BedBlock
					&& DockArena.isNearProtected(hitResult.getBlockPos(), DockArena.BLAST_MARGIN)) {
				return InteractionResult.FAIL;
			}
			if (targetState.is(Blocks.RESPAWN_ANCHOR)
					&& DockArena.isNearProtected(hitResult.getBlockPos(), DockArena.BLAST_MARGIN)) {
				return InteractionResult.FAIL;
			}
			net.minecraft.world.item.ItemStack held = player.getItemInHand(hand);
			String heldId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
			int margin = blockUseMargin(heldId, bedExplodes);
			if (margin >= 0 && DockArena.isNearProtected(hitResult.getBlockPos(), margin)) {
				return InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
		ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
			if (!DockArena.isArenaWorld(world)) {
				return;
			}
			net.minecraft.core.BlockPos pos = entity.blockPosition();
			if (entity instanceof EnderMan) {
				// Endermen pick up sand — never let one stand on or
				// right next to the arena.
				if (DockArena.isNearProtected(pos, 1)) {
					entity.discard();
				}
				return;
			}
			if (entity instanceof PrimedTnt || entity instanceof Creeper
					|| entity instanceof MinecartTNT || entity instanceof EndCrystal
					|| entity instanceof Fireball || entity instanceof SmallFireball
					|| entity instanceof WitherSkull || entity instanceof WitherBoss) {
				// Discard inside the blast margin: the closest a
				// surviving explosive can ever be is PROT_R + 8
				// blocks from the centre — 22 blocks past the outer
				// wall, far beyond even an end crystal's ~6-block
				// blast radius. This also catches Dok's own crystals
				// and anchors when the target stands near the wall.
				if (DockArena.isNearProtected(pos, DockArena.BLAST_MARGIN)) {
					entity.discard();
				}
			}
		});

		LOGGER.info("[PvP BOT] loaded — /dockkit, /pvpkit, /dock spawn | /dock remove | /dock help");
	}
}

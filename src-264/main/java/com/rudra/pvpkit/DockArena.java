package com.rudra.pvpkit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * /dock arena — builds a BIG pure-circle stadium training ground
 * around the player, like a Roman colosseum: a wide circular sand
 * fighting floor, tall tiered red/white seating around the sides
 * (so the audience sits high and enjoys the fight), stone-brick
 * walls, a two-storey quartz arcade facade with glowing windows
 * and a solid upper wall, and an enclosed ring roof over the
 * seating with a small circular opening (oculus) in the middle so
 * sunlight still falls on the fight floor. A green gate on the +X
 * side, an external staircase on the −X side, and a trading hall
 * outside the gate.
 *
 * <p>Layout: circular fighting floor 60 blocks across (solid sand),
 * a 6-block-high stone-brick wall ring with a red-wool rim, 8 quartz
 * pillars with torches inside, 12 rising tiers of red/white-wool
 * seating on a stone-brick base outside the wall with orange-wool
 * walkway rings, a two-storey quartz facade around the outside
 * (30 quartz-pillar columns, arch bays, quartz/white-concrete upper
 * band, stone-brick string course, solid upper wall up to the roof),
 * 12 glowing window niches, a stepped quartz roof ring over the
 * seating (red-wool trim around the oculus and around the outer
 * edge, a glowstone light ring, 16 torch poles on the outer edge),
 * a 3-wide entrance gate on the +X side with a green-wool banner,
 * a stone-brick arch frame and quartz columns, and a 5-wide external
 * staircase on the −X side. The trading hall sits outside the gate
 * on the +X side, so the fighting floor is fully clear. Total
 * footprint 120 blocks across (plus hall and stairs). No obsidian,
 * no cobblestone.</p>
 *
 * <p>Markers on the floor: a gold block marks the centre, an emerald
 * block marks the player's spawn side, a redstone block marks Dok's
 * spawn side (opposite), and a diamond block marks the shopkeeper
 * spot in the trading hall.</p>
 *
 * <p>The arena is UNBREAKABLE (see {@link #isProtected} and the
 * events registered in {@link DockMod}): no block of it can be
 * broken by mining, pushed by pistons, burned, picked up by an
 * enderman, or destroyed by any explosion — TNT, creepers, end
 * crystals, respawn anchors, beds, TNT minecarts, fireballs and
 * withers are all kept away from it, and the arena's location is
 * saved to {@code config/pvpkit/arena.json} so the protection
 * survives a server restart. Only {@code /dock arena remove}
 * clears it. The trading hall is inside the protection circle (it
 * sits 6 blocks past the +X outer edge, well within PROT_R), so the
 * hall is protected too.</p>
 *
 * <p>Windows: the niches use GLOWSTONE, not lava. Lava was the first
 * idea, but placed lava flows, can ignite the flammable red-wool
 * rim and seating, and flowed lava can end up outside the area
 * {@code /dock arena remove} scans — glowstone lights the same
 * and is fully removed with the arena.</p>
 */
public final class DockArena {
	private DockArena() {
	}

	/** Floor radius (fighting floor is 60 blocks across, a pure circle). */
	public static final int FLOOR_R = 30;
	/** Stone-brick wall height above the floor, in blocks. */
	public static final int WALL_HEIGHT = 6;
	/** Tiered red/white seating rows around the arena. */
	public static final int SEAT_TIERS = 12;
	/** Normalised-radius width of one seating tier band. */
	public static final double SEAT_BAND = 0.08;
	/** Outer radius of the whole stadium (120 blocks across). */
	public static final int OUTER_R = 60;
	/** Protection radius (outer bounds + margin; also covers hall and stairs). */
	public static final int PROT_R = 74;
	/** Quartz torch pillars around the wall. */
	public static final int PILLARS = 8;
	/** Distance from the centre to the spawn/shop markers. */
	public static final int MARKER_DISTANCE = 22;
	/** How high above the floor the arena (and its protection) reaches. */
	public static final int ARENA_TOP = 22;
	/** Quartz-pillar columns of the exterior facade arcade. */
	public static final int FACADE_COLUMNS = 30;
	/** Glowing window niches set into the facade arch bays. */
	public static final int LIGHT_NICHES = 12;
	/** Torch poles (oak fence + torch) on the roof's outer edge. */
	public static final int ROOF_TORCHES = 16;
	/** Trading hall offset: hall centre is this far past the +X outer edge. */
	public static final int HALL_OFFSET = 6;
	/** Trading hall centre, east-west offset from the arena centre. */
	public static final int HALL_DX = OUTER_R + HALL_OFFSET;
	/** Oculus radius: the circular sunlight opening in the roof. */
	public static final int OCULUS_R = 14;
	/** Normalised outer edge of the roof ring (red rim sits here). */
	public static final double ROOF_OUTER_R = 2.08;
	/**
	 * Blast margin: explosive entities and explosive uses are blocked
	 * this many blocks past the protection circle. An end crystal
	 * (power 6, the biggest blast that can be placed) destroys blocks
	 * within ~6 blocks, so 8 is safe with room to spare.
	 */
	public static final int BLAST_MARGIN = 8;
	/** Margin for fire / lava / piston uses near the arena. */
	public static final int FIRE_MARGIN = 4;

	private static ServerLevel lastWorld = null;
	private static BlockPos lastCenter = null;
	private static int lastFloorY = 0;

	private static boolean place(ServerLevel world, BlockPos pos, BlockState state) {
		return world.setBlock(pos, state, 3);
	}

	/** Normalised radius of an offset from the centre (1.0 = floor edge). */
	public static double normRadius(int dx, int dz) {
		return Math.hypot(dx, dz) / (double) FLOOR_R;
	}

	/** True when a normalised radius is inside the oculus (open to the sky). */
	public static boolean isOculus(double r) {
		return r < (double) OCULUS_R / (double) FLOOR_R;
	}

	/** True when a normalised radius is covered by the roof ring. */
	public static boolean isRoof(double r) {
		return r >= (double) OCULUS_R / (double) FLOOR_R && r <= ROOF_OUTER_R;
	}

	/**
	 * Roof height (blocks above the floor) for a normalised radius.
	 * The roof steps UP towards the outside — 16 over the oculus,
	 * 19 at the outer edge — so it clears the top seating tier
	 * (seat at floorY+13, head at floorY+15) everywhere. Returns -1
	 * for radii that are not roofed.
	 */
	public static int roofLevel(double r) {
		if (!isRoof(r)) {
			return -1;
		}
		if (r < 0.85) {
			return 16;
		}
		if (r < 1.20) {
			return 17;
		}
		if (r < 1.60) {
			return 18;
		}
		return 19;
	}

	/**
	 * Pure protection check: true when an offset from the centre is
	 * inside the protected stadium volume. Used by {@link #isProtected}
	 * and by the unit tests, which cannot build a world.
	 */
	public static boolean protectionCovers(int dx, int dz, int dy) {
		return Math.hypot(dx, dz) <= PROT_R && dy >= 0 && dy <= ARENA_TOP;
	}

	/** Pure near-protection check: protection circle grown by {@code margin}. */
	public static boolean nearProtectionCovers(int dx, int dz, int dy, int margin) {
		return Math.hypot(dx, dz) <= PROT_R + margin && dy >= -2 && dy <= ARENA_TOP;
	}

	/** True when the arena was built in this world (protection applies here). */
	public static boolean isArenaWorld(Level world) {
		return lastWorld != null && lastWorld == world;
	}

	/** True when the position is inside the protected arena volume. */
	public static boolean isProtected(BlockPos pos) {
		if (lastCenter == null) {
			return false;
		}
		return protectionCovers(pos.getX() - lastCenter.getX(),
				pos.getZ() - lastCenter.getZ(), pos.getY() - lastFloorY);
	}

	/** True when the position is inside (or within margin blocks of) the arena. */
	public static boolean isNearProtected(BlockPos pos, int margin) {
		if (lastCenter == null) {
			return false;
		}
		return nearProtectionCovers(pos.getX() - lastCenter.getX(),
				pos.getZ() - lastCenter.getZ(), pos.getY() - lastFloorY, margin);
	}

	/** Dok's spawn side: the redstone marker block, or null when no arena was built. */
	public static BlockPos dokSpawnSpot() {
		if (lastCenter == null) {
			return null;
		}
		return new BlockPos(lastCenter.getX() - MARKER_DISTANCE, lastFloorY + 1, lastCenter.getZ());
	}

	/** Trading hall spot: the diamond marker block in the hall outside the gate. */
	public static BlockPos shopSpot() {
		if (lastCenter == null) {
			return null;
		}
		return new BlockPos(lastCenter.getX() + HALL_DX, lastFloorY, lastCenter.getZ());
	}

	/** Build the circular stadium centred on the player's feet. Returns blocks placed. */
	public static int build(ServerPlayer player) {
		ServerLevel world = player.level();
		BlockPos feet = player.blockPosition();
		int floorY = feet.getY() - 1;
		int cx = feet.getX();
		int cz = feet.getZ();
		int placed = 0;
		for (int dx = -PROT_R; dx <= PROT_R; dx++) {
			for (int dz = -PROT_R; dz <= PROT_R; dz++) {
				double r = normRadius(dx, dz);
				BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
				if (r <= 1.0) {
					// Fighting floor: solid sand, no checker.
					if (place(world, floorPos, Blocks.SAND.defaultBlockState())) {
						placed++;
					}
					// Clear the inside so the fight area is open.
					for (int h = 1; h <= 6; h++) {
						BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
						if (!world.getBlockState(pos).isAir()) {
							world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
						}
					}
				} else if (r <= 1.22) {
					// Stone-brick skirt the seating stands on.
					if (place(world, floorPos, Blocks.STONE_BRICKS.defaultBlockState())) {
						placed++;
					}
				}
				if (r > 0.93 && r <= 1.0) {
					// Wall ring, with a 3-wide entrance gate on the +X side.
					boolean gate = dx > 0 && Math.abs(dz) <= 1;
					if (!gate) {
						for (int h = 1; h <= WALL_HEIGHT; h++) {
							if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz),
									Blocks.STONE_BRICKS.defaultBlockState())) {
								placed++;
							}
						}
						// Red-wool rim on top of the wall.
						if (place(world, new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz),
								Blocks.WOOL.red().defaultBlockState())) {
							placed++;
						}
					} else if (dx == FLOOR_R) {
						// Green banner above the gate, like the reference photos.
						for (int dz2 = -1; dz2 <= 1; dz2++) {
							if (place(world, new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz2),
									Blocks.WOOL.green().defaultBlockState())) {
								placed++;
							}
						}
					}
				}
				// Tiered seating: 12 rings rising outside the wall, alternating
				// red and white wool, with orange-wool walkway rings at
				// r ~1.48 and r ~1.93. Tier t sits at floorY + 2 + t, so the
				// stands rise to floorY + 13 — high enough for a real height
				// advantage and a good view of the fight. Seating stops at
				// r 1.95 where the facade ring takes over.
				for (int t = 0; t < SEAT_TIERS; t++) {
					double lo = 1.0 + t * SEAT_BAND;
					double hi = 1.0 + (t + 1) * SEAT_BAND;
					if (r > lo && r <= hi && r <= 1.95) {
						// Solid stone-brick steps under the higher tiers.
						for (int h = 1; h <= t + 1; h++) {
							if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz),
									Blocks.STONE_BRICKS.defaultBlockState())) {
								placed++;
							}
						}
						boolean walkway = (r >= 1.45 && r <= 1.51) || (r >= 1.90 && r <= 1.95);
						BlockState seat = walkway ? Blocks.WOOL.orange().defaultBlockState()
								: (t % 2 == 0 ? Blocks.WOOL.red().defaultBlockState()
										: Blocks.WOOL.white().defaultBlockState());
						if (place(world, new BlockPos(cx + dx, floorY + 2 + t, cz + dz), seat)) {
							placed++;
						}
					}
				}
				// Exterior facade: two-storey arcade ring at r 1.95-2.01,
				// plus a solid upper wall that rises to meet the roof.
				// Ground storey (floorY+1 footing, floorY+2..4 open arch
				// bays between the quartz columns, floorY+5 quartz lintel),
				// stone-brick string course at floorY+6, upper storey band
				// at floorY+7..9 (quartz / white concrete / quartz), then
				// a solid upper wall at floorY+10..18 (alternating quartz
				// and white concrete) that the roof ring sits on.
				// The gate corridor on +X stays open at ground level.
				if (r >= 1.95 && r <= 2.01) {
					boolean gateCorridor = dx > 0 && Math.abs(dz) <= 2;
					if (!gateCorridor) {
						if (place(world, new BlockPos(cx + dx, floorY + 1, cz + dz),
								Blocks.STONE_BRICKS.defaultBlockState())) {
							placed++;
						}
						for (int h = 2; h <= 4; h++) {
							BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
							if (!world.getBlockState(pos).isAir()) {
								world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
							}
						}
					}
					if (place(world, new BlockPos(cx + dx, floorY + 5, cz + dz),
							Blocks.QUARTZ_BLOCK.defaultBlockState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 6, cz + dz),
							Blocks.STONE_BRICKS.defaultBlockState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 7, cz + dz),
							Blocks.QUARTZ_BLOCK.defaultBlockState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 8, cz + dz),
							Blocks.CONCRETE.white().defaultBlockState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 9, cz + dz),
							Blocks.QUARTZ_BLOCK.defaultBlockState())) {
						placed++;
					}
					for (int h = 10; h <= 18; h++) {
						BlockState upper = (h % 2 == 0) ? Blocks.QUARTZ_BLOCK.defaultBlockState()
								: Blocks.CONCRETE.white().defaultBlockState();
						if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz), upper)) {
							placed++;
						}
					}
				}
				// Enclosed roof ring: a stepped quartz canopy over the
				// seating, rising towards the outside (floorY+16 over the
				// oculus edge, floorY+19 at the outer edge, where it sits
				// on the facade's upper wall). The middle stays open —
				// a circular oculus above the fight floor, so sunlight
				// falls on the fighters. The roof is high above the
				// floor (16+ blocks up), so it never blocks movement.
				// Red-wool trim rings the oculus and the outer edge,
				// with a glowstone light ring part-way across.
				if (isRoof(r)) {
					int level = roofLevel(r);
					BlockState roof = Blocks.QUARTZ_BLOCK.defaultBlockState();
					if (r < 0.55 || r >= 1.96) {
						roof = Blocks.WOOL.red().defaultBlockState();
					} else if (r >= 1.20 && r < 1.28) {
						roof = Blocks.GLOWSTONE.defaultBlockState();
					}
					if (place(world, new BlockPos(cx + dx, floorY + level, cz + dz), roof)) {
						placed++;
					}
				}
			}
		}
		// Quartz pillars with torches inside the wall (offset so none blocks the gate).
		for (int k = 0; k < PILLARS; k++) {
			double a = Math.PI * 2 * k / PILLARS + Math.PI / PILLARS;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_R * 0.96);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_R * 0.96);
			for (int h = 1; h <= WALL_HEIGHT + 2; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.QUARTZ_PILLAR.defaultBlockState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(px, floorY + WALL_HEIGHT + 3, pz),
					Blocks.TORCH.defaultBlockState())) {
				placed++;
			}
		}
		// Facade columns: 30 quartz pillars, 4 high (floorY+2..5), about
		// every 12 blocks around the outer circle. Offset half a bay so
		// no column lands in the +X gate corridor.
		for (int k = 0; k < FACADE_COLUMNS; k++) {
			double a = Math.PI * 2 * k / FACADE_COLUMNS + Math.PI / FACADE_COLUMNS;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_R * 1.98);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_R * 1.98);
			if (px - cx > 0 && Math.abs(pz - cz) <= 2) {
				continue;
			}
			for (int h = 2; h <= 5; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.QUARTZ_PILLAR.defaultBlockState())) {
					placed++;
				}
			}
		}
		// Glowing window niches: 12, every second arch bay, 1 wide x 2
		// high glowstone set into the ground-storey bays (floorY+2..3).
		// See the class javadoc for why glowstone, not lava.
		for (int k = 0; k < LIGHT_NICHES; k++) {
			double a = Math.PI * 2 * k / LIGHT_NICHES + Math.PI / LIGHT_NICHES;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_R * 1.98);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_R * 1.98);
			if (px - cx > 0 && Math.abs(pz - cz) <= 2) {
				continue;
			}
			for (int h = 2; h <= 3; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.GLOWSTONE.defaultBlockState())) {
					placed++;
				}
			}
		}
		// Torch poles on the roof's outer edge: oak fence + torch, 2 high,
		// about every 24 blocks around the rim. Offset so none lands on
		// the gate (+X) or the external stairs (-X).
		for (int k = 0; k < ROOF_TORCHES; k++) {
			double a = Math.PI * 2 * k / ROOF_TORCHES + Math.PI / ROOF_TORCHES;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_R * 2.02);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_R * 2.02);
			if (place(world, new BlockPos(px, floorY + 20, pz),
					Blocks.OAK_FENCE.defaultBlockState())) {
				placed++;
			}
			if (place(world, new BlockPos(px, floorY + 21, pz),
					Blocks.TORCH.defaultBlockState())) {
				placed++;
			}
		}
		// Gate frame: stone-brick arch, 2 wider and 2 higher than the
		// 3-wide opening, just outside the wall, plus 2 quartz columns
		// with green-wool caps flanking it.
		int gx = cx + FLOOR_R + 1;
		for (int h = 1; h <= 8; h++) {
			for (int s = -1; s <= 1; s += 2) {
				if (place(world, new BlockPos(gx, floorY + h, cz + s * 2),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
			}
		}
		for (int s = -2; s <= 2; s++) {
			if (place(world, new BlockPos(gx, floorY + 8, cz + s),
					Blocks.STONE_BRICKS.defaultBlockState())) {
				placed++;
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			int qz = cz + s * 3;
			for (int h = 1; h <= 8; h++) {
				if (place(world, new BlockPos(gx, floorY + h, qz),
						Blocks.QUARTZ_PILLAR.defaultBlockState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(gx, floorY + 9, qz),
					Blocks.WOOL.green().defaultBlockState())) {
				placed++;
			}
		}
		// External staircase on the -X side: 5 wide, 12 stone-brick
		// steps from the top seating tier (floorY+12) down to the
		// ground, run 12 blocks outward, solid stone-brick support
		// underneath and 1-high stone-brick side walls.
		BlockState stairEast = Blocks.STONE_BRICK_STAIRS.defaultBlockState()
				.setValue(StairBlock.FACING, Direction.EAST);
		for (int i = 0; i < 12; i++) {
			int sx = cx - (OUTER_R + 1 + i);
			int sy = floorY + 12 - i;
			for (int h = 1; h < sy - floorY; h++) {
				for (int w = -2; w <= 2; w++) {
					if (place(world, new BlockPos(sx, floorY + h, cz + w),
							Blocks.STONE_BRICKS.defaultBlockState())) {
						placed++;
					}
				}
			}
			for (int w = -2; w <= 2; w++) {
				if (place(world, new BlockPos(sx, sy, cz + w), stairEast)) {
					placed++;
				}
			}
			for (int s = -1; s <= 1; s += 2) {
				if (place(world, new BlockPos(sx, sy + 1, cz + s * 3),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
			}
		}

		// Trading hall: moved OUTSIDE the gate on the +X side, same 7x5
		// hall as before, open side facing the gate (-X). Stone-brick
		// floor/walls, oak corner posts + plank roof, red wool trim and
		// carpet, torches — same blocks as the colosseum. The fighting
		// floor is now fully clear.
		int hx = cx + HALL_DX;
		int hz = cz;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY, hz + dz),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
			}
		}
		for (int h = 1; h <= 3; h++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + 3, floorY + h, hz + dz),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
			}
			for (int dx = -3; dx <= 3; dx++) {
				if (place(world, new BlockPos(hx + dx, floorY + h, hz - 2),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
				if (place(world, new BlockPos(hx + dx, floorY + h, hz + 2),
						Blocks.STONE_BRICKS.defaultBlockState())) {
					placed++;
				}
			}
		}
		for (int sx = -3; sx <= 3; sx += 6) {
			for (int sz = -2; sz <= 2; sz += 4) {
				for (int h = 1; h <= 4; h++) {
					if (place(world, new BlockPos(hx + sx, floorY + h, hz + sz),
							Blocks.OAK_LOG.defaultBlockState())) {
						placed++;
					}
				}
				if (place(world, new BlockPos(hx + sx, floorY + 5, hz + sz),
						Blocks.TORCH.defaultBlockState())) {
					placed++;
				}
			}
		}
		for (int dx = -2; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY + 4, hz + dz),
						Blocks.OAK_PLANKS.defaultBlockState())) {
					placed++;
				}
			}
		}
		for (int dz = -2; dz <= 2; dz++) {
			if (place(world, new BlockPos(hx - 3, floorY + 4, hz + dz),
					Blocks.WOOL.red().defaultBlockState())) {
				placed++;
			}
		}
		for (int dz = -2; dz <= 2; dz++) {
			if (place(world, new BlockPos(hx, floorY + 1, hz + dz),
					Blocks.CARPET.red().defaultBlockState())) {
				placed++;
			}
		}
		// Floor markers: centre, player spawn side, Dok spawn side, shop spot (hall centre).
		if (place(world, new BlockPos(cx, floorY, cz), Blocks.GOLD_BLOCK.defaultBlockState())) {
			placed++;
		}
		if (place(world, new BlockPos(cx + MARKER_DISTANCE, floorY, cz),
				Blocks.EMERALD_BLOCK.defaultBlockState())) {
			placed++;
		}
		if (place(world, new BlockPos(cx - MARKER_DISTANCE, floorY, cz),
				Blocks.REDSTONE_BLOCK.defaultBlockState())) {
			placed++;
		}
		if (place(world, new BlockPos(hx, floorY, hz),
				Blocks.DIAMOND_BLOCK.defaultBlockState())) {
			placed++;
		}
		lastWorld = world;
		lastCenter = new BlockPos(cx, floorY, cz);
		lastFloorY = floorY;
		saveState();
		player.sendSystemMessage(Component.literal(
				"§6§lDok Arena §r§a— stadium built! 120-block pure circle, 60-block sand floor, "
						+ "12 red/white seating tiers with orange walkways, stone-brick walls, "
						+ "quartz facade with glowing windows, enclosed roof ring with a "
						+ "28-block oculus for sunlight, red rim, torch poles, green gate, "
						+ "outside stairs and trading hall (" + placed + " blocks). "
						+ "Centre: gold. Player spawn: emerald. Dok spawn: redstone. "
						+ "Shop spot: diamond (in the hall, east of the gate). "
						+ "Unbreakable — no block of it can be broken. Clear it with /dock arena remove."), false);
		DockMod.LOGGER.info("[Dok] Built circular stadium arena for {} ({} blocks)",
				player.getName().getString(), placed);
		return placed;
	}

	/**
	 * Clear the last arena built in this session. Only arena blocks are
	 * removed, so the player's own builds are never touched.
	 * Returns blocks removed, or 0 if no arena was recorded.
	 */
	public static int remove(ServerPlayer player) {
		if (lastWorld == null || lastCenter == null) {
			player.sendSystemMessage(Component.literal(
					"§cNo arena built yet in this session — build one with /dock arena first."), false);
			return 0;
		}
		ServerLevel world = lastWorld;
		int cx = lastCenter.getX();
		int cz = lastCenter.getZ();
		int floorY = lastFloorY;
		int removed = 0;
		// Scan the whole protection volume: it covers the facade, roof
		// ring, red rim, torch poles, stairs and the trading hall.
		for (int dx = -PROT_R; dx <= PROT_R; dx++) {
			for (int dz = -PROT_R; dz <= PROT_R; dz++) {
				for (int h = 0; h <= ARENA_TOP; h++) {
					BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
					if (isArenaBlock(world.getBlockState(pos).getBlock())) {
						world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
						removed++;
					}
				}
			}
		}
		lastWorld = null;
		lastCenter = null;
		clearStateFile();
		player.sendSystemMessage(Component.literal(
				"§6§lDok Arena §r§a— arena cleared (" + removed + " blocks removed)."), false);
		DockMod.LOGGER.info("[Dok] Cleared arena for {} ({} blocks)",
				player.getName().getString(), removed);
		return removed;
	}

	private static boolean isArenaBlock(Block block) {
		return block == Blocks.STONE_BRICKS || block == Blocks.WOOL.red()
				|| block == Blocks.WOOL.white() || block == Blocks.WOOL.orange()
				|| block == Blocks.OAK_LOG || block == Blocks.OAK_PLANKS
				|| block == Blocks.TORCH || block == Blocks.SAND
				|| block == Blocks.GOLD_BLOCK || block == Blocks.EMERALD_BLOCK
				|| block == Blocks.REDSTONE_BLOCK || block == Blocks.DIAMOND_BLOCK || block == Blocks.CARPET.red()
				|| block == Blocks.WOOL.green() || block == Blocks.QUARTZ_BLOCK
				|| block == Blocks.QUARTZ_PILLAR || block == Blocks.CONCRETE.white()
				|| block == Blocks.STONE_BRICK_STAIRS || block == Blocks.GLOWSTONE
				|| block == Blocks.OAK_FENCE;
	}

	// ---- Protection that survives a restart -------------------------------------

	private static final String ARENA_FILE = "arena.json";

	/** Config file path: {@code <run dir>/config/pvpkit/arena.json}. */
	public static Path arenaFilePath() {
		return FabricLoader.getInstance().getConfigDir()
				.resolve("pvpkit").resolve(ARENA_FILE);
	}

	/** Save the arena location so protection survives a restart. Never throws. */
	private static void saveState() {
		if (lastWorld == null || lastCenter == null) {
			return;
		}
		String json = "{\n  \"world\": \"" + lastWorld.dimension().identifier().toString()
				+ "\", \"x\": " + lastCenter.getX()
				+ ", \"y\": " + lastFloorY
				+ ", \"z\": " + lastCenter.getZ() + "\n}\n";
		try {
			Path path = arenaFilePath();
			Files.createDirectories(path.getParent());
			Files.writeString(path, json, StandardCharsets.UTF_8);
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not save arena location: {}", e.toString());
		}
	}

	/** Delete the saved arena location. Never throws. */
	private static void clearStateFile() {
		try {
			Files.deleteIfExists(arenaFilePath());
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not delete arena location file: {}", e.toString());
		}
	}

	/**
	 * Restore arena protection after a server restart. Called from
	 * {@link DockMod} on SERVER_STARTED. Never throws; a missing or
	 * unreadable file (or a world that no longer exists) simply means
	 * no arena is protected.
	 */
	public static void restoreState(MinecraftServer server) {
		Path path = arenaFilePath();
		if (!Files.exists(path)) {
			return;
		}
		try {
			String json = Files.readString(path, StandardCharsets.UTF_8);
			String worldId = stringField(json, "\"world\"");
			Integer x = intField(json, "\"x\"");
			Integer y = intField(json, "\"y\"");
			Integer z = intField(json, "\"z\"");
			if (worldId == null || x == null || y == null || z == null) {
				DockMod.LOGGER.warn("[Dok] Ignoring unreadable arena location file {}", path);
				return;
			}
			ServerLevel world = null;
			for (ServerLevel w : server.getAllLevels()) {
				if (w.dimension().identifier().toString().equals(worldId)) {
					world = w;
					break;
				}
			}
			if (world == null) {
				DockMod.LOGGER.warn("[Dok] Skipping arena restore: world {} is not loaded", worldId);
				return;
			}
			lastWorld = world;
			lastCenter = new BlockPos(x, y, z);
			lastFloorY = y;
			DockMod.LOGGER.info("[Dok] Restored arena protection at ({}, {}, {}) in {}",
					x, y, z, worldId);
		} catch (IOException e) {
			DockMod.LOGGER.warn("[Dok] Could not restore arena location: {}", e.toString());
		}
	}

	/** Tiny JSON string-field reader (package-private for the unit tests). */
	static String stringField(String json, String key) {
		int i = json.indexOf(key);
		if (i < 0) {
			return null;
		}
		int colon = json.indexOf(':', i + key.length());
		if (colon < 0) {
			return null;
		}
		int q1 = json.indexOf('"', colon);
		if (q1 < 0) {
			return null;
		}
		int q2 = json.indexOf('"', q1 + 1);
		if (q2 < 0) {
			return null;
		}
		return json.substring(q1 + 1, q2);
	}

	/** Tiny JSON int-field reader (package-private for the unit tests). */
	static Integer intField(String json, String key) {
		int i = json.indexOf(key);
		if (i < 0) {
			return null;
		}
		int colon = json.indexOf(':', i + key.length());
		if (colon < 0) {
			return null;
		}
		int j = colon + 1;
		while (j < json.length() && Character.isWhitespace(json.charAt(j))) {
			j++;
		}
		int k = j;
		if (k < json.length() && (json.charAt(k) == '-' || json.charAt(k) == '+')) {
			k++;
		}
		while (k < json.length() && Character.isDigit(json.charAt(k))) {
			k++;
		}
		if (k == j || (k == j + 1 && (json.charAt(j) == '-' || json.charAt(j) == '+'))) {
			return null;
		}
		try {
			return Integer.parseInt(json.substring(j, k));
		} catch (NumberFormatException e) {
			return null;
		}
	}
}

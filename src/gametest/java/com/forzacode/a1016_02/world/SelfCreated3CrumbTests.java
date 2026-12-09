package com.forzacode.a1016_02.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import com.forzacode.a1016_02.core.CostBudget;
import com.forzacode.a1016_02.core.CpuClock;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc.WorldSc;
import com.forzacode.a1016_02.world.sc2.kit.Decided;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.Sc34Config;
import com.forzacode.a1016_02.world.sc2.kit.Sites;
import com.forzacode.a1016_02.world.sc2.kit.SizeClass;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import com.forzacode.a1016_02.world.sc2.kit.Terrains;
import com.forzacode.a1016_02.world.sc2.s32.CrumbData;
import com.forzacode.a1016_02.world.sc2.s32.CrumbData.Crumb;
import com.forzacode.a1016_02.world.sc2.s19.LinePlan;
import com.forzacode.a1016_02.world.sc2.s19.Sc19Config;
import com.forzacode.a1016_02.world.sc2.s32.CrumbFeature;
import com.forzacode.a1016_02.world.sc2.s32.CrumbFooting;
import com.forzacode.a1016_02.world.sc2.s32.CrumbIndex;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLaying;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Line;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Tier;
import com.forzacode.a1016_02.world.sc2.s32.CrumbRules;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Cell;
import com.forzacode.a1016_02.world.sc2.s32.S32;
import com.forzacode.a1016_02.world.sc2.s32.Sc32Config;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * R3-C's game tests (docs/SELF_CREATED_2_R3.md, "32"): the lines (A toward the spawn, B and C turned, 19's two; their
 * stops at another place's box and the spawn's clearance; dropped when short), the tiers' spacing and straightness, each
 * kind's crumbs by tier in the original blocks (the pillar form in water), footing (no face over 3 within 2, no lava
 * within 8, no deep water but the pillar, the canopy's hole), never in a structure's box, near the spawn or outside its
 * own chunk, a line built chunk by chunk equal to the same line built live, a line fixed once, 32b (a newcomer near, the
 * seers away: taken once a line, once a day; the seer near: not; given back by the switch), 32c (moved toward the base,
 * every block kept, never by another base or a placed block, the spur's second step, its caps), asleep neither. Each
 * test works in its own rows of one patch far out ({@link #X0}, {@link #BASE_Z}): no two tests' boxes share a chunk, and
 * the patch is one, its rows 32 apart, so the chunks the chunk system makes and lights round every loaded box (a ring
 * round each) are made once, not once a test. Only a box's own chunks are loaded (and 32c's land round its base).
 */
public class SelfCreated3CrumbTests {
	private static final String ENV = "a1016_02:world/s32";
	static final int BASE_X = 16 * ThreadLocalRandom.current().nextInt(150_000, 190_000);
	private static final int BASE_Z = 16 * ThreadLocalRandom.current().nextInt(150_000, 190_000);
	/**
	 * The test land's grass: the game test world's own top (sandstone from over the bedrock to y 3), so {@link #flat} only
	 * turns its top seven blocks to dirt and grass, light for light, instead of cutting the land down to y -61 (some 64
	 * blocks of sandstone a column taken out, the light worked out again through every block of it: what made these tests
	 * costly). Every height in the tests is from this one.
	 */
	static final int GRASS = 3;
	private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	/** How high a patch is cleared at least (and to the land's own top where that is higher). */
	private static final int HIGH = GRASS + 30;

	private static int slotX(int k) {
		return BASE_X + k * 2048;
	}

	/**
	 * The one patch's x (every line from here, 640 east). Its rows, as z offsets from {@link #BASE_Z} (each a multiple of
	 * 32, so of 16: a row's chunk alignment is what it always was), each row's box 14 either side, so in two chunk rows of
	 * its own: the chunk-by-chunk test 0, 64, 128; 32b 32, 96; the rises 160, 224; footing 192; sight 256; 32c 288, 352
	 * and its base's land (x0 + 232 to x0 + 312) from 445 to 700.
	 */
	private static final int X0 = slotX(1);
	private static final int ROW_SAME = 0;
	private static final int ROW_GONE = 32;
	private static final int ROW_RISES = 96;
	private static final int ROW_FOOTING = 192;
	private static final int ROW_SIGHT = 256;
	private static final int ROW_PULL = 288;
	/** R4-C's rows, past 32c's base land: the quiet lines built (three rows, 64 apart), then the runtime laying (two). */
	private static final int ROW_QUIET = 768;
	private static final int ROW_LAY = 960;

	// --- helpers ---

	/** A box's own chunks (what a test reads or writes stays inside its boxes). */
	private static List<ChunkPos> chunksOf(BoundingBox box) {
		List<ChunkPos> out = new ArrayList<>();
		for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
			for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
				out.add(new ChunkPos(cx, cz));
			}
		}
		return out;
	}

	/** A box's own chunks, each kept by a ticket, loaded side by side ({@link TestChunks}). */
	private static void load(ServerLevel level, BoundingBox box) {
		TestChunks.load(level, chunksOf(box));
	}

	/**
	 * Every chunk these boxes' {@link #flat} calls will load, ticketed and loaded side by side up front (made together, not
	 * one box after another); with {@code ring}, one chunk round each box too (32c's land, where a move looks for loaded
	 * footing).
	 */
	private static void prepare(ServerLevel level, List<BoundingBox> boxes, boolean ring) {
		java.util.LinkedHashSet<ChunkPos> chunks = new java.util.LinkedHashSet<>();
		for (BoundingBox box : boxes) {
			chunks.addAll(ring ? TestChunks.around(box) : chunksOf(box));
		}
		TestChunks.load(level, new ArrayList<>(chunks));
	}

	private static void prepare(ServerLevel level, List<BoundingBox> boxes) {
		prepare(level, boxes, false);
	}

	/** A corridor's box: {@code x0 - 24} to {@code x0 + 680}, 14 either side of {@code z0}. */
	private static BoundingBox corridorBox(int x0, int z0) {
		return new BoundingBox(x0 - 24, GRASS - 6, z0 - 14, x0 + 680, HIGH, z0 + 14);
	}

	/**
	 * Back to the flat test land in this box (air over the grass, dirt 6 under it), only what differs set. Read through each
	 * column's chunk (what the level's read does inside the world), never under the world's floor (nothing can be set there).
	 */
	private static void flat(ServerLevel level, BoundingBox box) {
		load(level, box);
		BlockState air = Blocks.AIR.defaultBlockState();
		BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
		BlockState dirt = Blocks.DIRT.defaultBlockState();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int from = Math.max(GRASS - 6, level.getMinY());
		for (int x = box.minX(); x <= box.maxX(); x++) {
			for (int z = box.minZ(); z <= box.maxZ(); z++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(x >> 4, z >> 4);
				int top = Math.min(level.getMaxY(), Math.max(box.maxY(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, x, z)));
				for (int y = from; y <= top; y++) {
					BlockState want = y > GRASS ? air : y == GRASS ? grass : dirt;
					if (chunk.getBlockState(at.set(x, y, z)) != want) {
						level.setBlock(at, want, FLAGS);
					}
				}
			}
		}
	}

	/** Flat, loaded land from {@code from} toward {@code toward}, {@code length} out and 10 either side. */
	static void flatToward(ServerLevel level, BlockPos from, BlockPos toward, int length) {
		double len = Math.hypot(toward.getX() - from.getX(), toward.getZ() - from.getZ());
		double ux = (toward.getX() - from.getX()) / len;
		double uz = (toward.getZ() - from.getZ()) / len;
		List<BoundingBox> boxes = new ArrayList<>();
		for (int k = 0; k <= length; k += 12) {
			int x = (int) Math.floor(from.getX() + 0.5 + ux * k);
			int z = (int) Math.floor(from.getZ() + 0.5 + uz * k);
			boxes.add(new BoundingBox(x - 10, GRASS - 6, z - 10, x + 10, HIGH, z + 10));
		}
		prepare(level, boxes, true);
		for (BoundingBox box : boxes) {
			flat(level, box);
		}
	}

	private static void fill(ServerLevel level, BoundingBox box, BlockState state) {
		for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			level.setBlock(p, state, FLAGS);
		}
	}

	private static Snapshot snapshot(BlockPos spawn) {
		return new Snapshot(true, Stage.TRACES, spawn, 0x32A1L, 0x32B2L, Map.of(), true);
	}

	/** Round 3's last line version: the lines its worlds keep finishing (D-117); its tests build it. */
	static final int ROUND3 = 2;

	/**
	 * A line of round 3 (version {@value #ROUND3}, its shipped tiers) of this kind running east from (x, z), {@code length}
	 * long, its place's box a stub west of its start.
	 */
	static Line line(String key, String kind, int x, int z, double angle, int length) {
		return new Line(key, kind, x, z, angle, length, ROUND3, key.hashCode() * 31L, new int[] {x - 20, z - 8, x - 6, z + 8}, CrumbLines.round3Tiers());
	}

	/**
	 * Round 4's quiet line (version {@value CrumbLines#SPARSE}) of this kind from (x, z) toward a spawn far east, laid
	 * out by {@link CrumbLines#plan} with the defaults and every place having one, its place a stub west of its start; the
	 * first seed from {@code seed} on whose line has {@code crumbs} crumbs (0: any).
	 */
	static Line quiet(String key, String kind, int x, int z, long seed, int crumbs) {
		return quiet(key, kind, x, z, seed, crumbs, -1);
	}

	/** {@link #quiet}, its light on its crumb number {@code lit} among its crumbs (-1: any or none). */
	static Line quiet(String key, String kind, int x, int z, long seed, int crumbs, int lit) {
		Sc32Config c = new Sc32Config();
		c.lineShare = 1.0;
		for (long s = seed;; s++) {
			From f = new From(kind, key, x, z, new BoundingBox(x - 20, 0, z - 8, x - 6, 40, z + 8), s, null);
			List<Line> lines = CrumbLines.plan(f, List.of(), x + 100_000, z, c, 0x32D1L, 0x32D2L, null);
			if (!lines.isEmpty() && (crumbs == 0 || lines.getFirst().spots().size() == crumbs)
					&& (lit < 0 || lines.getFirst().spots().size() > lit && lines.getFirst().spots().get(lit).lit())) {
				Line l = lines.getFirst();
				return new Line(key, l.kind(), l.x(), l.z(), l.angle(), l.length(), l.version(), l.seed(), l.own(), l.tiers());
			}
		}
	}

	/** True if a crumb's light is what its spot says: a torch block where it says, none where it is unlit. */
	private static boolean lightAsPlanned(ServerLevel level, Spot spot, Crumb crumb) {
		BlockPos t = crumb.torchAt();
		if (!spot.lit()) {
			return t == null;
		}
		return t != null && level.getBlockState(t).getBlock() instanceof net.minecraft.world.level.block.BaseTorchBlock;
	}

	static From from(String kind, int x, int z) {
		return new From(kind, kind + "@test", x, z, new BoundingBox(x - 30, 0, z - 30, x + 30, 60, z + 30), 0x5EEDL, null);
	}

	static double degrees(double a) {
		double d = Math.toDegrees(a) % 360;
		return d < 0 ? d + 360 : d;
	}

	static double turn(double a, double b) {
		double d = Math.abs(degrees(a) - degrees(b)) % 360;
		return d > 180 ? 360 - d : d;
	}

	/**
	 * What stands in the corridor (x0 to x1, 8 either side of z, from 4 under the grass to 10 over it) but the land's air,
	 * grass and dirt, keyed by its z off {@code z} plus {@code dz}. Read through each column's chunk (the level's own read
	 * inside the world; under the world's floor that read is air, left out either way).
	 */
	private static Map<BlockPos, BlockState> corridor(ServerLevel level, int x0, int x1, int z, int dz) {
		Map<BlockPos, BlockState> out = new HashMap<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		int from = Math.max(GRASS - 4, level.getMinY());
		for (int x = x0; x <= x1; x++) {
			for (int a = -8; a <= 8; a++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(x >> 4, (z + a) >> 4);
				for (int y = from; y <= GRASS + 10; y++) {
					BlockState s = chunk.getBlockState(at.set(x, y, z + a));
					if (!s.isAir() && !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.DIRT)) {
						out.put(new BlockPos(x, y, a + dz), s);
					}
				}
			}
		}
		return out;
	}

	// --- the lines ---

	// --- the things ---

	static Spot spotOf(String kind, Tier tier, int k) {
		Line l = line("t/" + kind, kind, 0, 0, 0.0, 640);
		for (Spot s : l.spots()) {
			if (s.tier() == tier && s.k() == k) {
				return s;
			}
		}
		throw new IllegalStateException("no " + tier + " " + k);
	}

	static Map<Block, Integer> own(List<Cell> cells) {
		Map<Block, Integer> out = new HashMap<>();
		for (Cell c : cells) {
			if (c.own()) {
				out.merge(c.state().getBlock(), 1, Integer::sum);
			}
		}
		return out;
	}

	/** The kinds (the gallery's list, for the tests). */
	static final class CrumbGalleryKinds {
		static final List<String> ALL = List.of("s16", "s16d", "s17", "s18", "s19", "s20");
	}

	// --- footing, live ---

	/**
	 * Built live over the land: a crumb by a face over 3 steps along its line away from it or is skipped; none within 8
	 * of lava; a far one over deep water is skipped and a near one stands on a cobblestone pillar; one under trees has the
	 * leaves over it taken off (a 3 x 3 to the sky); every crumb in its own point's chunk; none in a box kept out.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aCrumbFindsFootingOrStepsAsideNeverByAFaceLavaOrDeepWater(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_FOOTING;
		flat(level, corridorBox(x0, z0));
		Line l = line("t/footing/" + x0, "s17", x0, z0, 0.0, 640);
		Map<Integer, Spot> byD = new HashMap<>();
		for (Spot s : l.spots()) {
			byD.put(s.d(), s);
		}
		// A wall 6 high across the line at the near crumb at 96 (its west face 2 east of it).
		fill(level, new BoundingBox(x0 + 98, GRASS + 1, z0 - 10, x0 + 104, GRASS + 6, z0 + 10), Blocks.STONE.defaultBlockState());
		// Lava 5 off the mid crumb at 264.
		fill(level, new BoundingBox(x0 + 264, GRASS, z0 + 5, x0 + 265, GRASS, z0 + 6), Blocks.LAVA.defaultBlockState());
		// Deep water under the near crumb at 144 and the first far one.
		Spot far0 = l.spots().stream().filter(s -> s.tier() == Tier.FAR).findFirst().orElseThrow();
		fill(level, new BoundingBox(x0 + 138, GRASS - 3, z0 - 8, x0 + 150, GRASS, z0 + 8), Blocks.WATER.defaultBlockState());
		fill(level, new BoundingBox(far0.x() - 10, GRASS - 3, far0.z() - 10, far0.x() + 10, GRASS, far0.z() + 10), Blocks.WATER.defaultBlockState());
		// Trees over the mid crumb at 312: leaves from 4 to 8 over the ground, a 9 x 9.
		fill(level, new BoundingBox(x0 + 308, GRASS + 5, z0 - 4, x0 + 316, GRASS + 9, z0 + 4), Blocks.OAK_LEAVES.defaultBlockState()
				.setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
		// A box kept out round the mid crumb at 192.
		List<BoundingBox> keepOut = List.of(new BoundingBox(x0 + 186, -64, z0 - 6, x0 + 198, 100, z0 + 6));
		List<Crumb> built = CrumbFeature.live(level, l, snapshot(new BlockPos(x0 - 100_000, 0, z0)), new Sc32Config(), keepOut);
		CrumbData.dropPending();
		Map<Integer, Crumb> at = new HashMap<>();
		for (Crumb c : built) {
			at.put(c.index(), c);
			helper.assertTrue(c.at().getX() >> 4 == (byD.get(spotD(l, c.index())).x() >> 4), "a crumb outside its point's chunk: " + c);
		}
		Crumb byWall = at.get(byD.get(96).index());
		helper.assertTrue(byWall == null || byWall.at().getX() <= x0 + 98 - 3 - 1, "a crumb by the face: " + byWall);
		helper.assertTrue(!at.containsKey(byD.get(264).index()), "a crumb by lava");
		helper.assertTrue(!at.containsKey(far0.index()), "a far crumb in deep water");
		Crumb pillar = at.get(byD.get(144).index());
		helper.assertTrue(pillar != null, "no crumb over the water at 144");
		int cobble = 0;
		for (int y = GRASS - 3; y <= GRASS; y++) {
			cobble += level.getBlockState(new BlockPos(pillar.at().getX(), y, pillar.at().getZ())).is(Blocks.COBBLESTONE) ? 1 : 0;
		}
		helper.assertTrue(cobble >= 3, "no pillar in the water: " + cobble);
		helper.assertTrue(!at.containsKey(byD.get(192).index()), "a crumb in a box kept out");
		Crumb under = at.get(byD.get(312).index());
		helper.assertTrue(under != null, "no crumb under the trees");
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int y = GRASS + 5; y <= GRASS + 9; y++) {
					BlockPos p = new BlockPos(under.at().getX() + dx, y, under.at().getZ() + dz);
					helper.assertTrue(!level.getBlockState(p).is(BlockTags.LEAVES), "leaves over the crumb at " + p);
				}
			}
		}
		helper.assertTrue(level.getBlockState(new BlockPos(under.at().getX() + 3, GRASS + 7, under.at().getZ())).is(BlockTags.LEAVES),
				"the leaves round the hole went too");
		// A face rule held round every crumb built.
		for (Crumb c : built) {
			for (int dx = -2; dx <= 2; dx++) {
				helper.assertTrue(!level.getBlockState(new BlockPos(c.at().getX() + dx, GRASS + 4, c.at().getZ())).is(Blocks.STONE), "a crumb by the wall " + c);
			}
		}
		helper.succeed();
	}

	/**
	 * FIX-R3-C (R3A-7), line version 2: among the shifts that hold, a crumb takes the highest ground (a mid crumb steps
	 * onto a mound 2 high 2 to 5 along from its point), and a far one looks up to {@value CrumbFooting#FAR_SHIFT} along (it
	 * stands on a mound 6 to 8 along); the same line fixed at version 1 keeps the first that holds (both on the flat).
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aCrumbTakesTheHighestFootingItMayFromVersion2(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		List<String> wrong = new ArrayList<>();
		int[] rise = new int[2];
		prepare(level, List.of(corridorBox(x0, BASE_Z + ROW_RISES + 64), corridorBox(x0, BASE_Z + ROW_RISES + 128)));
		for (int v = 1; v <= 2; v++) {
			int z0 = BASE_Z + ROW_RISES + 64 * v;
			flat(level, corridorBox(x0, z0));
			Line base = line("t/rises/" + x0, "s17", x0, z0, 0.0, 640);
			Line l = new Line(base.key() + "/" + v, base.kind(), base.x(), base.z(), base.angle(), base.length(), v, base.seed(), base.own(), base.tiers());
			Spot mid = l.spots().stream().filter(s -> s.tier() == Tier.MID && Math.floorMod(s.x(), 16) <= 9).findFirst().orElseThrow();
			Spot far = l.spots().stream().filter(s -> s.tier() == Tier.FAR && (Math.floorMod(s.x(), 16) <= 6 || Math.floorMod(s.x(), 16) >= 9)).findFirst()
					.orElseThrow();
			fill(level, new BoundingBox(mid.x() + 2, GRASS + 1, mid.z() - 3, mid.x() + 5, GRASS + 2, mid.z() + 3), Blocks.DIRT.defaultBlockState());
			int dir = Math.floorMod(far.x(), 16) <= 6 ? 1 : -1;
			int a = far.x() + 6 * dir;
			int b = far.x() + 8 * dir;
			fill(level, new BoundingBox(Math.min(a, b), GRASS + 1, far.z() - 2, Math.max(a, b), GRASS + 2, far.z() + 2), Blocks.DIRT.defaultBlockState());
			List<Crumb> built = CrumbFeature.live(level, l, snapshot(new BlockPos(x0 - 100_000, 0, z0)), new Sc32Config(), List.of());
			CrumbData.dropPending();
			Crumb m = built.stream().filter(c -> c.index() == mid.index()).findFirst().orElse(null);
			Crumb f = built.stream().filter(c -> c.index() == far.index()).findFirst().orElse(null);
			if (m == null || f == null) {
				wrong.add("version " + v + ": a crumb not built (mid " + m + ", far " + f + ")");
				continue;
			}
			boolean midUp = m.at().getX() >= mid.x() + 2 && m.at().getX() <= mid.x() + 5;
			boolean farUp = Math.abs(f.at().getX() - far.x()) >= 6;
			if (v == 2 && (!midUp || !farUp)) {
				wrong.add("version 2 not on the rises: mid at " + m.at().toShortString() + " (point " + mid.x() + "), far at " + f.at().toShortString() + " (point "
						+ far.x() + ")");
			}
			if (v == 1 && (midUp || farUp)) {
				wrong.add("version 1 moved: mid at " + m.at().toShortString() + ", far at " + f.at().toShortString());
			}
			rise[v - 1] = m.at().getY() + f.at().getY();
		}
		if (rise[1] - rise[0] != 4) {
			wrong.add("the two rises: " + (rise[1] - rise[0]) + " higher, not 4");
		}
		helper.assertTrue(wrong.isEmpty(), "rises: " + wrong);
		helper.succeed();
	}

	/**
	 * R3A-7's sight check, on open land (it is what the real run counts): from beside every built crumb, at a walker's eye,
	 * the next one toward the place is in view; a wall 6 high across the line between two mid crumbs hides the one past it.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void theNextCrumbIsInViewOnOpenLandAndAWallHidesIt(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_SIGHT;
		List<String> wrong = new ArrayList<>();
		for (String kind : List.of("s20", "s16", "s17")) {
			Line l = line("t/sight/" + kind + x0, kind, x0, z0, 0.0, 640);
			// Flat again before each kind (the first time: flat from whatever was there).
			flat(level, corridorBox(x0, z0));
			List<Crumb> built = new ArrayList<>(CrumbFeature.live(level, l, snapshot(new BlockPos(x0 - 100_000, 0, z0)), new Sc32Config(), List.of()));
			CrumbData.dropPending();
			built.sort(java.util.Comparator.comparingInt(Crumb::index));
			for (int i = 1; i < built.size(); i++) {
				if (!nextInView(level, built.get(i), built.get(i - 1))) {
					wrong.add(kind + ": " + built.get(i).tier() + built.get(i).index() + " does not see " + built.get(i - 1).index());
				}
			}
			if (kind.equals("s20")) {
				Crumb a = built.stream().filter(c -> c.tier() == Tier.MID).skip(1).findFirst().orElseThrow();
				Crumb b = built.get(built.indexOf(a) - 1);
				int wall = (a.at().getX() + b.at().getX()) / 2;
				fill(level, new BoundingBox(wall, GRASS + 1, z0 - 10, wall, GRASS + 6, z0 + 10), Blocks.STONE.defaultBlockState());
				if (nextInView(level, a, b)) {
					wrong.add("seen through a wall: " + a.index() + " to " + b.index());
				}
			}
		}
		helper.assertTrue(wrong.isEmpty(), "sight: " + wrong);
		helper.succeed();
	}

	/** A walker's eye beside {@code from}, 3 toward {@code to} (past its widest thing), on the land there (under a tree, not on it). */
	static Vec3 walkerEye(ServerLevel level, Crumb from, Crumb to) {
		double dx = to.at().getX() - from.at().getX();
		double dz = to.at().getZ() - from.at().getZ();
		double len = Math.max(1, Math.hypot(dx, dz));
		double x = from.at().getX() + 0.5 + dx / len * 3;
		double z = from.at().getZ() + 0.5 + dz / len * 3;
		return new Vec3(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z))
				+ com.forzacode.a1016_02.core.Gallery.EYE, z);
	}

	/**
	 * True if from a walker's eye beside {@code from} some cell of {@code to}'s post is in view: the sight line to it meets
	 * nothing, or meets {@code to}'s own thing first (anything within 2 of its foot across and from its ground to over its
	 * top: a thing is wider than its post).
	 */
	static boolean nextInView(ServerLevel level, Crumb from, Crumb to) {
		Vec3 eye = walkerEye(level, from, to);
		List<BlockPos> cells = new ArrayList<>(to.cells());
		java.util.Collections.reverse(cells);
		int top = to.at().getY() + Math.max(1, to.height());
		for (BlockPos cell : cells) {
			net.minecraft.world.phys.BlockHitResult hit = level.clip(new net.minecraft.world.level.ClipContext(eye, Vec3.atCenterOf(cell),
					net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE,
					net.minecraft.world.phys.shapes.CollisionContext.empty()));
			if (hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS) {
				return true;
			}
			BlockPos at = hit.getBlockPos();
			if (Math.max(Math.abs(at.getX() - to.at().getX()), Math.abs(at.getZ() - to.at().getZ())) <= 2 && at.getY() >= to.at().getY() - 1 && at.getY() <= top + 1) {
				return true;
			}
		}
		return false;
	}

	private static int spotD(Line l, int index) {
		for (Spot s : l.spots()) {
			if (s.index() == index) {
				return s.d();
			}
		}
		return -1;
	}

	/**
	 * A line built chunk by chunk (worldgen's path, the chunks in a shuffled order) equals the same line built live,
	 * block for block; each chunk's pass writes only in that chunk; nothing within the spawn's clearance. Both keep out the
	 * same (nothing): the test level is shared, so another test's structure start or reference, or a scar planned in it,
	 * kept worldgen's row out of a crumb its live twin built (FIX-R4-III, the review's item 7; 2 of 10 runs failed so).
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aLineBuiltChunkByChunkEqualsTheSameLineBuiltLiveAndEachChunkWritesOnlyInItself(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_SAME;
		int moved = 64;
		prepare(level, List.of(corridorBox(x0, z0), corridorBox(x0, z0 + moved), corridorBox(x0, z0 + 2 * moved)));
		flat(level, corridorBox(x0, z0));
		flat(level, corridorBox(x0, z0 + moved));
		Sc32Config c = new Sc32Config();
		Snapshot snap = snapshot(new BlockPos(x0 - 100_000, 0, z0));
		Line one = line("t/same/a/" + x0, "s16", x0, z0, 0.0, 640);
		Line two = new Line("t/same/b/" + x0, "s16", x0, z0 + moved, 0.0, 640, one.version(), one.seed(),
				new int[] {one.own()[0], one.own()[1] + moved, one.own()[2], one.own()[3] + moved}, one.tiers());
		List<ChunkPos> chunks = new ArrayList<>();
		for (int cx = (x0 - 8) >> 4; cx <= (x0 + 660) >> 4; cx++) {
			for (int cz = (z0 - 16) >> 4; cz <= (z0 + 16) >> 4; cz++) {
				chunks.add(new ChunkPos(cx, cz));
			}
		}
		Collections.shuffle(chunks, new Random(7));
		int built = 0;
		for (ChunkPos chunk : chunks) {
			Map<BlockPos, BlockState> before = corridor(level, x0 - 8, x0 + 660, z0, 0);
			int n = CrumbFeature.decorate(level, chunk, snap, c, List.of(one), List.of());
			built += n;
			if (n > 0) {
				Map<BlockPos, BlockState> after = corridor(level, x0 - 8, x0 + 660, z0, 0);
				for (Map.Entry<BlockPos, BlockState> e : after.entrySet()) {
					BlockPos p = e.getKey();
					if (!e.getValue().equals(before.get(p))) {
						helper.assertTrue(p.getX() >> 4 == chunk.x() && (p.getZ() + z0) >> 4 == chunk.z(), "chunk " + chunk + " wrote at " + p);
					}
				}
			}
		}
		helper.assertTrue(built >= 15, "only " + built + " crumbs");
		List<Crumb> live = CrumbFeature.live(level, two, snap, c, List.of());
		CrumbData.dropPending();
		helper.assertTrue(live.size() == built, built + " by chunks, " + live.size() + " live; " + keptOut(level, chunks));
		Map<BlockPos, BlockState> a = corridor(level, x0 - 8, x0 + 660, z0, 0);
		Map<BlockPos, BlockState> b = corridor(level, x0 - 8, x0 + 660, z0 + moved, 0);
		List<String> differ = new ArrayList<>();
		for (BlockPos p : a.keySet()) {
			if (!a.get(p).equals(b.get(p)) && differ.size() < 6) {
				differ.add(p + " " + a.get(p) + " / " + b.get(p));
			}
		}
		helper.assertTrue(differ.isEmpty() && a.size() == b.size(), "they differ (" + a.size() + " / " + b.size() + "): " + differ + "; " + keptOut(level, chunks));
		// The spawn's clearance: with the spawn 300 out on the line, nothing within 256 of it.
		BlockPos spawn = new BlockPos(x0 + 300, GRASS, z0 + 2 * moved);
		flat(level, corridorBox(x0, z0 + 2 * moved));
		Line three = new Line("t/same/c/" + x0, "s16", x0, z0 + 2 * moved, 0.0, 640, one.version(), one.seed(), one.own(), one.tiers());
		for (Crumb crumb : CrumbFeature.live(level, three, snapshot(spawn), c, List.of())) {
			helper.assertTrue(crumb.at().distSqr(spawn) >= 255.0 * 255.0, "a crumb within the spawn's clearance: " + crumb.at());
		}
		CrumbData.dropPending();
		helper.succeed();
	}

	/** Reaches the index's package-private merge through its public pieces (fixed, then planned). */
	static final class Method {
		List<Line> withFixed(List<Line> planned, Snapshot s) {
			List<Line> out = new ArrayList<>();
			for (Line p : planned) {
				Line f = CrumbIndex.fixed(p.key());
				out.add(f != null ? f : p);
			}
			return out;
		}
	}

	// --- round 4's quiet lines (R4-C) ---

	/** What stands over the land within 14 of the line's row (z0) from x0 to x1, from 4 under the grass to 12 over it. */
	private static Map<BlockPos, BlockState> things(ServerLevel level, int x0, int x1, int z0) {
		Map<BlockPos, BlockState> out = new HashMap<>();
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		for (int x = x0; x <= x1; x++) {
			for (int z = z0 - 14; z <= z0 + 14; z++) {
				net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(x >> 4, z >> 4);
				for (int y = Math.max(GRASS - 4, level.getMinY()); y <= GRASS + 12; y++) {
					BlockState st = chunk.getBlockState(at.set(x, y, z));
					boolean land = st.isAir() || y <= GRASS && (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT));
					if (!land) {
						out.put(at.immutable(), st);
					}
				}
			}
		}
		return out;
	}

	/**
	 * R4-C (D-131, F6 as built): a quiet line of 17, 20 and 18 built by worldgen's path over the test land: only each kind's
	 * far thing (a bookshelf alone, the first night's dirt pillar, a bare trunk), at most a light in three and never two
	 * running (20's own torch under the same ration), nothing else lit (no glowstone, no light block), no dead ground, no
	 * hole cut in the trees over one, no pillar in water (a point over a pond is left out); the crumbs built 96 to 144
	 * apart along the line one after the other, none within 96 of the sign, up to 12 across (with the footing's fit), at
	 * most 5.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aQuietLineIsFarThingsAloneApartBarelyLitAndCutsNothing(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		String[] kinds = {"s17", "s20", "s18"};
		List<BoundingBox> rows = new ArrayList<>();
		for (int i = 0; i < kinds.length; i++) {
			rows.add(corridorBox(x0, BASE_Z + ROW_QUIET + 64 * i));
		}
		prepare(level, rows, true);
		Sc32Config c = new Sc32Config();
		List<String> wrong = new ArrayList<>();
		for (int i = 0; i < kinds.length; i++) {
			String kind = kinds[i];
			int z0 = BASE_Z + ROW_QUIET + 64 * i;
			flat(level, corridorBox(x0, z0));
			Line l = quiet("t/quiet/" + kind + "/" + x0, kind, x0, z0, 0x32E0L + 7 * i, 4);
			List<Spot> spots = l.spots();
			Spot wet = null;
			Spot leafy = null;
			BoundingBox canopy = null;
			if (i == 0) {
				// A pond 3 deep under the second crumb's every shift; leaves 5 to 8 over the ground round the third.
				wet = spots.get(1);
				fill(level, new BoundingBox(wet.x() - 8, GRASS - 2, wet.z() - 4, wet.x() + 8, GRASS, wet.z() + 4), Blocks.WATER.defaultBlockState());
				leafy = spots.get(2);
				canopy = new BoundingBox(leafy.x() - 4, GRASS + 5, leafy.z() - 4, leafy.x() + 4, GRASS + 8, leafy.z() + 4);
				fill(level, canopy, Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true));
			}
			List<Crumb> built = new ArrayList<>(CrumbFeature.live(level, l, snapshot(new BlockPos(x0 + 100_000, 0, z0)), c, List.of()));
			CrumbData.dropPending();
			built.sort(java.util.Comparator.comparingInt(Crumb::index));
			Map<BlockPos, BlockState> things = things(level, x0 - 8, x0 + c.lineMax + 24, z0);
			// Only its far thing's blocks stand on the land (and the test's own pond and leaves).
			for (Map.Entry<BlockPos, BlockState> e : things.entrySet()) {
				BlockState st = e.getValue();
				boolean mine = switch (kind) {
					case "s17" -> st.is(Blocks.BOOKSHELF);
					case "s20" -> st.is(Blocks.DIRT) || st.is(Blocks.TORCH);
					default -> st.is(BlockTags.LOGS);
				} || st.is(Blocks.REDSTONE_TORCH) || st.is(Blocks.WATER) || st.is(BlockTags.LEAVES);
				if (!mine || st.is(Blocks.GLOWSTONE) || st.is(Blocks.LIGHT) || st.is(Blocks.COBBLESTONE)) {
					wrong.add(kind + ": " + st.getBlock().getDescriptionId() + " at " + e.getKey().toShortString());
				}
			}
			if (built.size() < 2 || built.size() > 5) {
				wrong.add(kind + ": " + built.size() + " crumbs");
			}
			int lights = 0;
			for (int j = 0; j < built.size(); j++) {
				Crumb cr = built.get(j);
				double along = (cr.at().getX() - x0) * l.ux() + (cr.at().getZ() - z0) * l.uz();
				double aside = -(cr.at().getX() - x0) * l.uz() + (cr.at().getZ() - z0) * l.ux();
				if (Math.hypot(cr.at().getX() - x0, cr.at().getZ() - z0) < c.startAt || Math.abs(aside) > c.across + 2.5) {
					wrong.add(kind + ": crumb " + cr.index() + " at " + (int) along + " along, " + aside + " aside");
				}
				if (j > 0 && built.get(j - 1).index() == cr.index() - 1) {
					Crumb p = built.get(j - 1);
					double gap = along - ((p.at().getX() - x0) * l.ux() + (p.at().getZ() - z0) * l.uz());
					if (gap < c.minSpacing - 1 || gap > c.maxSpacing + 1) {
						wrong.add(kind + ": " + p.index() + " to " + cr.index() + " " + gap + " apart");
					}
					if (cr.torch() != -1 && p.torch() != -1) {
						wrong.add(kind + ": two lights running at " + cr.index());
					}
				}
				lights += cr.torch() != -1 ? 1 : 0;
				int idx = cr.index();
				Spot planned = spots.stream().filter(sp -> sp.index() == idx).findFirst().orElseThrow();
				if (!lightAsPlanned(level, planned, cr)) {
					wrong.add(kind + ": crumb " + idx + " lit " + planned.lit() + ", its torch " + cr.torchAt());
				}
				int high = cr.height();
				boolean shape = switch (kind) {
					case "s17" -> high == 1;
					case "s20" -> high == 3;
					default -> high >= 3 && high <= 5;
				};
				if (!shape) {
					wrong.add(kind + ": crumb " + cr.index() + " " + high + " high");
				}
				// No dead ground: the grass round it stays.
				for (int dx = -3; dx <= 3; dx++) {
					for (int dz = -3; dz <= 3; dz++) {
						BlockPos g = new BlockPos(cr.at().getX() + dx, GRASS, cr.at().getZ() + dz);
						if (!level.getBlockState(g).is(Blocks.GRASS_BLOCK)) {
							wrong.add(kind + ": " + level.getBlockState(g).getBlock().getDescriptionId() + " by crumb " + cr.index());
							dx = dz = 99;
						}
					}
				}
			}
			if (lights * c.torchEvery > built.size() || spots.stream().noneMatch(Spot::lit)) {
				wrong.add(kind + ": " + lights + " lights on " + built.size() + " (planned " + spots.stream().filter(Spot::lit).count() + ")");
			}
			if (wet != null) {
				int wetIndex = wet.index();
				if (built.stream().anyMatch(cr -> cr.index() == wetIndex)) {
					wrong.add("a crumb over the pond");
				}
				int leafyIndex = leafy.index();
				if (built.stream().noneMatch(cr -> cr.index() == leafyIndex)) {
					wrong.add("no crumb under the leaves");
				}
				int left = 0;
				for (BlockPos q : BlockPos.betweenClosed(canopy.minX(), canopy.minY(), canopy.minZ(), canopy.maxX(), canopy.maxY(), canopy.maxZ())) {
					left += level.getBlockState(q).is(BlockTags.LEAVES) ? 1 : 0;
				}
				if (left != 9 * 9 * 4) {
					wrong.add("leaves taken over a crumb: " + left + " of " + 9 * 9 * 4);
				}
			}
		}
		helper.assertTrue(wrong.isEmpty(), "quiet lines: " + wrong);
		helper.succeed();
	}

	/**
	 * R4-C's runtime laying ({@link CrumbLaying}, R4-1's call once a place is built after its land): a quiet line's crumbs
	 * are laid into the live level through the trace service, one batch each; one by a block a player placed is left out
	 * for good, one the service refuses now (a veto, as when it is in view) waits and is laid on a later pass, one worldgen
	 * built already counts as laid (nothing written twice); the line is finished once each is done with. Asleep nothing is
	 * laid; a crumb in a chunk inhabited past the bound is left out for good, the rest laid.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aPlaceBuiltLaterHasItsLineLaidOutOfViewAndFinishedLater(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_LAY;
		prepare(level, List.of(corridorBox(x0, z0), corridorBox(x0, z0 + 64), corridorBox(x0, z0 + 128)), true);
		flat(level, corridorBox(x0, z0));
		flat(level, corridorBox(x0, z0 + 64));
		flat(level, corridorBox(x0, z0 + 128));
		String prefix = CrumbLines.prefix(0x32E5L + BASE_X, 3L);
		Line l = quiet(prefix + "s16@1,1/A", "s16", x0, z0, 0x32E7L, 4, 0);
		List<Spot> spots = l.spots();
		Sc32Config c = new Sc32Config();
		Snapshot snap = snapshot(new BlockPos(x0 + 100_000, 0, z0));
		CrumbData data = new CrumbData();
		// The second: a block a player placed 3 to its side.
		BlockPos placed = new BlockPos(spots.get(1).x(), GRASS + 1, spots.get(1).z() + 3);
		ServerPlayer placer = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		level.setBlock(placed, Blocks.COBBLESTONE.defaultBlockState(), FLAGS);
		Services.watch().onPlaced(placer, level, placed, Blocks.COBBLESTONE.defaultBlockState());
		// The third: the trace service refuses every edit round it (what it does while someone sees it).
		Spot held = spots.get(2);
		com.forzacode.a1016_02.core.TraceVeto veto = (lv, pos) -> Math.abs(pos.getX() - held.x()) <= 8 && Math.abs(pos.getZ() - held.z()) <= 16;
		Services.traces().addVeto(veto);
		// The fourth: worldgen built it already (kept, nothing in the land here).
		Spot fourth = spots.get(3);
		data.add(new Crumb(l.key(), fourth.index(), Tier.FAR, new BlockPos(fourth.x(), GRASS + 1, fourth.z()), 1, -1, false));
		List<String> wrong = new ArrayList<>();
		Line l2 = quiet(prefix + "s20@1,2/A", "s20", x0, z0 + 64, 0x32E9L, 0, 1);
		Line l3 = quiet(prefix + "s18@1,3/A", "s18", x0, z0 + 128, 0x32EBL, 0, 0);
		net.minecraft.world.level.chunk.LevelChunk inhabited = level.getChunk(l2.spots().getFirst().x() >> 4, l2.spots().getFirst().z() >> 4);
		try {
			CrumbLaying.Progress p = CrumbLaying.layLine(level, data, l, snap, c, CrumbLaying.INHABITED_MAX, true);
			if (p.laid() != 1 || p.waiting() != 1 || p.done() != 3 || !data.laying(l.key())) {
				wrong.add("first pass " + p + ", laying " + data.laying(l.key()));
			}
			Crumb first = data.line(l.key()).get(spots.get(0).index());
			if (first == null || !level.getBlockState(first.at()).is(Blocks.BRICKS) || !lightAsPlanned(level, spots.get(0), first)) {
				wrong.add("the first not laid with its light: " + first);
			}
			for (Spot s : List.of(spots.get(1), held, fourth)) {
				if (bricksNear(level, s) > 0) {
					wrong.add("bricks by " + s.index());
				}
			}
			if (!data.layDone(l.key(), spots.get(1).index()) || data.layDone(l.key(), held.index())) {
				wrong.add("done with: placed " + data.layDone(l.key(), spots.get(1).index()) + ", held " + data.layDone(l.key(), held.index()));
			}
			if (CrumbLaying.retry(level, data, snap, c, true) != 0) {
				wrong.add("laid while refused");
			}
			Services.traces().removeVeto(veto);
			int later = CrumbLaying.retry(level, data, snap, c, true);
			Crumb laid = data.line(l.key()).get(held.index());
			if (later != 1 || laid == null || !level.getBlockState(laid.at()).is(Blocks.BRICKS) || data.laying(l.key())) {
				wrong.add("later: " + later + " laid, " + laid + ", still laying " + data.laying(l.key()));
			}
			if (bricksNear(level, spots.get(1)) > 0 || bricksNear(level, fourth) > 0) {
				wrong.add("laid by the placed block or over worldgen's");
			}
			// Asleep: nothing; then a chunk lived in past the bound: its crumb left out, the rest laid.
			CrumbData data2 = new CrumbData();
			CrumbLaying.Progress asleep = CrumbLaying.layLine(level, data2, l2, snap, c, CrumbLaying.INHABITED_MAX, false);
			if (asleep.laid() != 0 || asleep.waiting() != l2.spots().size()) {
				wrong.add("asleep " + asleep);
			}
			inhabited.setInhabitedTime(CrumbLaying.INHABITED_MAX + 1);
			int awake = CrumbLaying.retry(level, data2, snap, c, true);
			if (awake != l2.spots().size() - 1 || data2.line(l2.key()).containsKey(l2.spots().getFirst().index()) || data2.laying(l2.key())) {
				wrong.add("awake " + awake + " of " + l2.spots().size() + ", " + data2.line(l2.key()).keySet());
			}
			// Each laid with its light as planned: 20's plain torch on its pillar, 18's red one beside its trunk.
			CrumbLaying.Progress whole = CrumbLaying.layLine(level, data2, l3, snap, c, CrumbLaying.INHABITED_MAX, true);
			if (whole.laid() != l3.spots().size()) {
				wrong.add("18's line " + whole);
			}
			for (Line line : List.of(l2, l3)) {
				for (Spot sp : line.spots()) {
					Crumb cr = data2.line(line.key()).get(sp.index());
					if (cr != null && !lightAsPlanned(level, sp, cr)) {
						wrong.add(line.kind() + " crumb " + sp.index() + " lit " + sp.lit() + ", its torch " + cr.torchAt() + " "
								+ (cr.torchAt() == null ? "" : level.getBlockState(cr.torchAt())));
					}
				}
			}
		} finally {
			Services.traces().removeVeto(veto);
			inhabited.setInhabitedTime(0L);
			Plans.forget(prefix);
		}
		helper.assertTrue(wrong.isEmpty(), "laying: " + wrong);
		helper.succeed();
	}

	/** After wave 1 (FIX-R4-I): two rows past R4-C's laying rows, for a place worldgen builds late. */
	private static final int ROW_LATE = 1216;

	/**
	 * A place of {@code kind} whose sign is (x, z) on the test land, its box a stub west of it, its start's seed the first
	 * from {@code seed} whose place has a line (the share); of round 4 ({@code size}, hour 3) or kept before it (null).
	 */
	private static Decided.Decision place(String kind, int x, int z, long seed, Sc32Config c, @Nullable SizeClass size) {
		long s = seed;
		while (!CrumbLines.chosen(s, c.lineShare)) {
			s++;
		}
		BlockPos sign = new BlockPos(x, GRASS + 1, z);
		Start start = new Start(sign, Direction.WEST, 0, s);
		BoundingBox box = new BoundingBox(x - 20, GRASS - 4, z - 8, x - 6, GRASS + 20, z + 8);
		return new Decided.Decision(kind, ChunkPos.containing(sign), start, box, sign, sign.west(6), Direction.WEST, sign, GRASS, "made", size,
				size == null ? 0.0 : 3.0);
	}

	/**
	 * The crumb seam after wave 1: the index asks the kit for a site's state now ({@code CrumbIndex.exists}: a pending
	 * place has no line; once worldgen builds it, it has); a site worldgen builds is handed to the server thread
	 * ({@code Decided.takeBuilt}); its line is planned off the server thread ({@code CrumbIndex.ofPlace} on a worker, as
	 * {@code CrumbLaying.built} plans it) and the first {@code lay} of the place then only lays: every crumb laid, and the
	 * server thread's CPU for that call under 5 ms (machine-scaled, {@link CostBudget}). The numbers are logged.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void aPlaceWorldgenBuildsLateIsHandedOverAndItsFirstLayOnlyLays(GameTestHelper helper) throws Exception {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		Sc32Config c = new Sc32Config();
		// A row whose corridors the test land leaves a line on (a village or a place of the test land near one stops it short).
		int row = BASE_Z + ROW_LATE;
		for (int k = 0; k < 16; k++, row += 128) {
			Snapshot probe = snapshot(new BlockPos(x0 + 100_000, 0, row + 32));
			if (SelfCreated4ArrivalTests.plannedSpots(level, place("s16", x0, row, 0x5A7E0L, c, null), probe, c, Terrains.noise(level)) >= 2
					&& SelfCreated4ArrivalTests.plannedSpots(level, place("s16", x0, row + 64, 0x5A7F0L, c, SizeClass.SMALL), probe, c, Terrains.noise(level)) >= 2) {
				break;
			}
		}
		int z0 = row;
		int z1 = z0 + 64;
		Snapshot snap = snapshot(new BlockPos(x0 + 100_000, 0, z0 + 32));
		Decided.Decision warm = place("s16", x0, z0, 0x5A7E0L, c, null);
		Decided.Decision late = place("s16", x0, z1, 0x5A7F0L, c, SizeClass.SMALL);
		prepare(level, List.of(corridorBox(x0, z0), corridorBox(x0, z1)), true);
		flat(level, corridorBox(x0, z0));
		flat(level, corridorBox(x0, z1));
		Snapshot due = new Snapshot(true, Stage.TRACES, snap.spawn(), snap.seed(), snap.salt(), Map.of(), true, 50.0, new Sc34Config());
		String prefix = CrumbLines.prefix(snap.seed(), snap.salt());
		List<String> wrong = new ArrayList<>();
		CrumbData data = new CrumbData();
		try {
			Decided.put(warm);
			Decided.put(late);
			if (CrumbIndex.exists(late) || CrumbLaying.lay(level, data, late, snap, c, CrumbLaying.INHABITED_MAX, true).laid() != 0) {
				wrong.add("a pending place has a line");
			}
			if (Decided.atGeneration(late, due, true) != Sites.State.BUILT || !CrumbIndex.exists(late)) {
				wrong.add("built by worldgen but no place: " + Decided.state(late));
			}
			List<Decided.Decision> handed = Decided.takeBuilt();
			if (handed.stream().noneMatch(d -> d.kind().equals(late.kind()) && d.chunk().equals(late.chunk()))) {
				wrong.add("not handed to the server thread: " + handed);
			}
			// Planned on a worker (the region's decisions, the villages, the footing over the noise), as CrumbLaying.built does.
			long[] planMs = new long[2];
			List<Line> lines = List.of();
			for (int i = 0; i < 2; i++) {
				Decided.Decision d = i == 0 ? warm : late;
				long t0 = System.nanoTime();
				lines = CompletableFuture.supplyAsync(() -> CrumbIndex.ofPlace(level, d, snap, c, Terrains.noise(level)), Util.backgroundExecutor())
						.get(30, TimeUnit.SECONDS);
				planMs[i] = (System.nanoTime() - t0) / 1_000_000;
				if (lines.isEmpty() || lines.getFirst().spots().size() < 2) {
					wrong.add("no line planned for " + CrumbIndex.placeId(d) + ": " + lines);
				}
			}
			// The warm-up place's first lay (class loading, the JIT's first pass), then the late place's first lay, timed.
			CrumbLaying.Progress first = CrumbLaying.lay(level, data, warm, snap, c, CrumbLaying.INHABITED_MAX, true);
			long t0 = CpuClock.nanos();
			CrumbLaying.Progress p = CrumbLaying.lay(level, data, late, snap, c, CrumbLaying.INHABITED_MAX, true);
			double layMs = (CpuClock.nanos() - t0) / 1e6;
			if (!lines.isEmpty()) {
				Line line = lines.getFirst();
				if (first.laid() < 2 || p.laid() != line.spots().size() || p.waiting() != 0 || data.laying(line.key())) {
					wrong.add("laid: warm-up " + first + ", late " + p + " of " + line.spots().size());
				}
				for (Spot sp : line.spots()) {
					Crumb cr = data.line(line.key()).get(sp.index());
					if (cr == null || !level.getBlockState(cr.at()).is(Blocks.BRICKS)) {
						wrong.add("crumb " + sp.index() + " not laid: " + cr);
					}
				}
			}
			double budget = CostBudget.of(5.0);
			Sc2RealNoise.log(String.format(java.util.Locale.ROOT, "s32 a late place: planned on a worker in %d / %d ms (wall, the first two places); its first lay "
					+ "on the server thread %.3f ms of %s (%d crumbs; budget %.1f ms, %s)", planMs[0], planMs[1], layMs, CpuClock.kind(), p.laid(), budget,
					CostBudget.note(5.0)));
			if (layMs > budget) {
				wrong.add(String.format(java.util.Locale.ROOT, "the first lay cost %.3f ms of the server thread (budget %.1f)", layMs, budget));
			}
		} finally {
			Decided.forget(warm.kind(), warm.chunk());
			Decided.forget(late.kind(), late.chunk());
			Plans.forget(prefix + CrumbIndex.placeId(warm));
			Plans.forget(prefix + CrumbIndex.placeId(late));
		}
		helper.assertTrue(wrong.isEmpty(), "a late place's line: " + wrong);
		helper.succeed();
	}

	/**
	 * FIX-R4-I's path end to end on the world's own data, in a test environment of its own (it moves the world's stage and
	 * clock): a place of round 4 built by worldgen when its start chunk generates late (the world at Traces and 50 played
	 * hours, the live snapshot) is handed over by the kit; the server's own tick ({@code S32}) takes it, its line is planned
	 * on a worker ({@code CrumbLaying.built}) and laid a tick or so later ({@code layPlanned}, then {@code lay} with the live
	 * snapshot and config) into the world's own crumb data: every crumb of its line laid on the land made for it, as
	 * bricks. Nothing of it is called by the test.
	 */
	@GameTest(environment = "a1016_02:world/sc4_late", maxTicks = 600)
	public void aPlaceWorldgenBuildsLateIsLaidByTheServersOwnTick(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		net.minecraft.server.MinecraftServer server = level.getServer();
		LiveWorld world = LiveWorld.keep(server);
		Decided.Decision[] late = {null};
		String[] key = {null};
		String[] prefix = {null};
		int[] waited = {0};
		boolean[] begun = {false};
		String[] firstRefusal = {null};
		Runnable cleanup = () -> {
			if (late[0] != null) {
				Decided.forget(late[0].kind(), late[0].chunk());
				Plans.forget(prefix[0] + CrumbIndex.placeId(late[0]));
			}
			if (key[0] != null) {
				CrumbData.get(server).finishLaying(key[0]);
			}
			world.restore();
		};
		helper.runAtTickTime(590, cleanup);
		helper.succeedWhen(() -> {
			if (!begun[0]) {
				// The world ready for crumbs first (its spawn known, its plans read: the first test of a run may come before).
				world.stage(Stage.TRACES);
				world.hours(50.0);
				Snapshot snap = Snapshot.current();
				Sc32Config c = S32.config();
				String notYet = CrumbFeature.refusal(snap, c);
				if (notYet != null && firstRefusal[0] == null) {
					firstRefusal[0] = notYet + " at tick " + server.getTickCount();
					System.out.println("[a1016] s32 a late place: the world not ready for crumbs yet: " + firstRefusal[0]);
				}
				helper.assertTrue(notYet == null && snap.clockOpen(), "the world not ready for crumbs: " + notYet);
				begun[0] = true;
				try {
					BlockPos spawn = snap.spawn();
					// A place whose line the kit plans with two crumbs or more on the test land (its villages and places leave room).
					Decided.Decision d = null;
					for (int tries = 0; d == null && tries < 40; tries++) {
						int x = spawn.getX() + 16 * ThreadLocalRandom.current().nextInt(240_000, 270_000);
						Decided.Decision probe = place("s16", x, spawn.getZ(), 0x5A800L + tries * 7919L, c, SizeClass.SMALL);
						if (SelfCreated4ArrivalTests.plannedSpots(level, probe, snap, c, Terrains.noise(level)) >= 2) {
							d = probe;
						}
					}
					if (d == null) {
						throw new IllegalStateException("no place with a line of two crumbs on the test land in 40 tries");
					}
					late[0] = d;
					prefix[0] = CrumbLines.prefix(snap.seed(), snap.salt());
					key[0] = CrumbLines.key(snap.seed(), snap.salt(), CrumbIndex.placeId(d), 'A');
					flatToward(level, d.sign(), spawn, 640);
					Decided.put(d);
					// Its start chunk generating now, its hour come: built, and handed over to the server thread.
					if (Decided.atGeneration(d, snap, true) != Sites.State.BUILT || !CrumbIndex.exists(d)) {
						throw new IllegalStateException("not built by worldgen: " + Decided.state(d));
					}
				} catch (RuntimeException e) {
					cleanup.run();
					throw e;
				}
				helper.assertTrue(false, "handed over");
			}
			waited[0]++;
			// The line is planned on a worker: a game test server runs its ticks back to back, so each tick leaves the time a
			// playing server leaves between two (600 ticks were about a second of wall time: a busy worker pool missed it).
			SelfCreated4ArrivalTests.pump(level);
			Line line = CrumbIndex.fixed(key[0]);
			CrumbData data = CrumbData.get(server);
			boolean done = line != null && line.spots().size() >= 2;
			if (done) {
				for (Spot sp : line.spots()) {
					done &= data.layDone(key[0], sp.index());
				}
			}
			helper.assertTrue(done, "not laid yet (" + waited[0] + " ticks): " + (line == null ? "no line fixed" : data.line(key[0]).size() + " of " + line.spots().size())
					+ "; waiting for the crumbs " + com.forzacode.a1016_02.world.sc2.s32.CrumbLaying.waiting() + ", refused now: "
					+ CrumbFeature.refusal(Snapshot.current(), S32.config()));
			for (Spot sp : line.spots()) {
				Crumb cr = data.line(key[0]).get(sp.index());
				helper.assertTrue(cr != null && level.getBlockState(cr.at()).is(Blocks.BRICKS), "crumb " + sp.index() + " not laid: " + cr);
			}
			System.out.println("[a1016] s32 a late place laid by the server's own tick in " + waited[0] + " ticks: " + line.spots().size() + " crumbs");
			cleanup.run();
		});
	}

	/** What worldgen's crumbs keep out of in these chunks (structures referenced, old scars planned): for a failure's message. */
	private static String keptOut(ServerLevel level, List<ChunkPos> chunks) {
		List<String> out = new ArrayList<>();
		com.forzacode.a1016_02.world.gen.ScarContext scars = com.forzacode.a1016_02.world.gen.ScarContext.current();
		com.forzacode.a1016_02.world.gen.ScarPlanner planner = scars == null ? null : scars.planner(level);
		for (ChunkPos c : chunks) {
			for (var start : level.structureManager().startsForStructure(c.x(), c.z(), st -> true)) {
				out.add(c + " start " + level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(start.getStructure())
						+ " " + start.getBoundingBox());
			}
			if (planner != null) {
				for (var plan : planner.pointPlansTouching(c)) {
					out.add(c + " scar " + plan.footprint());
				}
				planner.areaPlanAt(c.getMiddleBlockX(), c.getMiddleBlockZ()).ifPresent(plan -> out.add(c + " area scar " + plan.footprint()));
			}
		}
		return "kept out of: " + (out.size() > 8 ? out.subList(0, 8) + " (" + out.size() + ")" : out);
	}

	/** Bricks within 12 of a spot's point over the land. */
	private static int bricksNear(ServerLevel level, Spot s) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(s.x() - 12, GRASS + 1, s.z() - 12, s.x() + 12, GRASS + 3, s.z() + 12)) {
			n += level.getBlockState(p).is(Blocks.BRICKS) ? 1 : 0;
		}
		return n;
	}

	// --- 32b and 32c ---

	private static ServerPlayer player(GameTestHelper helper, double x, double z, float yaw) {
		ServerPlayer p = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		p.snapTo(x, GRASS + 1, z, yaw, 0.0F);
		p.setYHeadRot(yaw);
		return p;
	}

	private static final CrumbRules.Homes NO_HOMES = new CrumbRules.Homes() {
		@Override
		public Optional<BlockPos> base(UUID player) {
			return Optional.empty();
		}

		@Override
		public boolean nearAny(BlockPos pos, double radius) {
			return false;
		}
	};

	/**
	 * 32b: a crumb seen by one who then walks away is taken when a newcomer comes within 64 of it, out of view, through
	 * the ledger; not while the seer is near; once a line, once a day a world; the switch's give-back puts it back.
	 * Sightings need the crumb in front of one within 32.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void itWasRightHereTakesAPostOnceWhenTheSeersAreAwayAndGivesItBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_GONE;
		prepare(level, List.of(corridorBox(x0, z0), new BoundingBox(x0 - 24, GRASS - 6, z0 + 50, x0 + 680, HIGH, z0 + 78)));
		flat(level, corridorBox(x0, z0));
		Sc32Config c = new Sc32Config();
		Line l = line("t/gone/" + x0, "s17", x0, z0, 0.0, 640);
		List<Crumb> built = CrumbFeature.live(level, l, snapshot(new BlockPos(x0 - 100_000, 0, z0)), c, List.of());
		CrumbData.dropPending();
		CrumbData data = new CrumbData();
		built.forEach(data::add);
		Crumb post = built.stream().filter(cr -> cr.tier() == Tier.MID && cr.post()).findFirst().orElseThrow();
		helper.assertTrue(post.height() >= 4 && post.at().getY() == GRASS + 1 && level.getBlockState(post.at().above(3)).is(Blocks.BOOKSHELF),
				"17's mid post: " + post);
		// The seer looks at it from 20 east (yaw 90: west), then walks off.
		ServerPlayer seer = player(helper, post.at().getX() + 20.5, post.at().getZ() + 0.5, 90.0F);
		CrumbRules.LIVE.sample(level, data, seer, 1L, NO_HOMES);
		helper.assertTrue(data.hasSeen(seer.getUUID(), post.id()), "not seen from 20 in front");
		ServerPlayer blind = player(helper, post.at().getX() + 20.5, post.at().getZ() + 0.5, 180.0F);
		CrumbRules.LIVE.sample(level, data, blind, 1L, NO_HOMES);
		helper.assertTrue(!data.hasSeen(blind.getUUID(), post.id()), "seen with its back to it");
		ServerPlayer newcomer = player(helper, post.at().getX() + 50.5, post.at().getZ() + 0.5, 90.0F);
		// The seer near: not taken.
		String r0 = CrumbRules.LIVE.gone(level, data, List.of(seer, newcomer), 1L, c);
		helper.assertTrue(level.getBlockState(post.at().above(3)).is(Blocks.BOOKSHELF) && !data.goneFrom(l.key()),
				"taken with the seer near: " + r0 + ", seen by " + data.seers(post.id()).size() + ", seer " + seer.getUUID() + " newcomer " + newcomer.getUUID()
						+ " shelf " + level.getBlockState(post.at().above(3)));
		// The seer away: taken, every block, and the line marked.
		seer.snapTo(post.at().getX() + 150.5, GRASS + 1, post.at().getZ() + 0.5, 90.0F, 0.0F);
		data.see(seer.getUUID(), built.getLast().id());
		CrumbRules.LIVE.gone(level, data, List.of(seer, newcomer), 1L, c);
		helper.assertTrue(data.goneFrom(l.key()), "not taken with the seer away");
		Crumb taken = null;
		for (Crumb cr : built) {
			if (level.getBlockState(cr.at()).isAir() && cr.post()) {
				taken = cr;
			}
		}
		helper.assertTrue(taken != null, "nothing taken");
		for (BlockPos cell : taken.cells()) {
			helper.assertTrue(level.getBlockState(cell).isAir(), "a block of it left at " + cell);
		}
		// Once a line, once a day.
		int standing = 0;
		for (Crumb cr : built) {
			standing += cr.post() && !level.getBlockState(cr.at()).isAir() ? 1 : 0;
		}
		for (Crumb cr : built) {
			data.see(seer.getUUID(), cr.id());
		}
		CrumbRules.LIVE.gone(level, data, List.of(seer, newcomer), 2L, c);
		int after = 0;
		for (Crumb cr : built) {
			after += cr.post() && !level.getBlockState(cr.at()).isAir() ? 1 : 0;
		}
		helper.assertTrue(after == standing, "a second taken from the line");
		flat(level, new BoundingBox(x0 - 24, GRASS - 6, z0 + 50, x0 + 680, HIGH, z0 + 78));
		Line other = line("t/gone2/" + x0, "s19", x0, z0 + 64, 0.0, 640);
		List<Crumb> others = CrumbFeature.live(level, other, snapshot(new BlockPos(x0 - 100_000, 0, z0)), c, List.of());
		CrumbData.dropPending();
		others.forEach(data::add);
		for (Crumb cr : others) {
			data.see(seer.getUUID(), cr.id());
		}
		Crumb otherPost = others.stream().filter(Crumb::post).findFirst().orElseThrow();
		ServerPlayer second = player(helper, otherPost.at().getX() + 30.5, otherPost.at().getZ() + 0.5, 90.0F);
		CrumbRules.LIVE.gone(level, data, List.of(seer, newcomer, second), 1L, c);
		helper.assertTrue(!data.goneFrom(other.key()), "a second the same day");
		// The next day it may.
		CrumbRules.LIVE.gone(level, data, List.of(seer, newcomer, second), 2L, c);
		helper.assertTrue(data.goneFrom(other.key()), "not the next day either");
		// The switch gives it back.
		WorldSc.giveBackAll(level.getServer(), S32.CAUSE);
		helper.assertTrue(!level.getBlockState(taken.at()).isAir(), "not given back");
		helper.succeed();
	}

	/**
	 * 32c: a move owed tonight takes the line's farthest far post, every block of it, to 96 to 160 from the player's
	 * base on the line from it toward the nearest crumb they saw; never by another base or a block a player placed; the
	 * next night's goes 64 farther out; one a day a player, {@code m} a line; not by day.
	 */
	@GameTest(environment = ENV, maxTicks = 400)
	public void itCameCloserMovesTheFarthestFarPostTowardTheBaseAndTheSpurGrows(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		int x0 = X0;
		int z0 = BASE_Z + ROW_PULL;
		BlockPos base = new BlockPos(x0 + 300, GRASS + 1, z0 + 400);
		prepare(level, List.of(corridorBox(x0, z0), new BoundingBox(x0 - 24, GRASS - 6, z0 + 50, x0 + 680, HIGH, z0 + 78)));
		prepare(level, List.of(new BoundingBox(base.getX() - 64, GRASS - 6, base.getZ() - 190, base.getX() + 12, HIGH, base.getZ() + 12)), true);
		flat(level, corridorBox(x0, z0));
		flat(level, new BoundingBox(base.getX() - 64, GRASS - 6, base.getZ() - 190, base.getX() + 12, HIGH, base.getZ() + 12));
		Sc32Config c = new Sc32Config();
		c.pullPerLine = 2;
		String prefix = CrumbLines.prefix(0x32C2L + BASE_X, 1L);
		Line l = line(prefix + "s16@0,0/A", "s16", x0, z0, 0.0, 640);
		try {
			CrumbIndex.fix(l);
			List<Crumb> built = CrumbFeature.live(level, l, snapshot(new BlockPos(x0 - 100_000, 0, z0)), c, List.of());
			CrumbData.dropPending();
			CrumbData data = new CrumbData();
			built.forEach(data::add);
			List<Crumb> far = built.stream().filter(cr -> cr.tier() == Tier.FAR && cr.post()).toList();
			helper.assertTrue(far.size() >= 3, "far posts: " + far.size());
			Crumb last = far.getLast();
			BlockState was = level.getBlockState(last.at());
			BlockPos nearest = built.stream().filter(cr -> cr.tier() == Tier.MID).findFirst().orElseThrow().at();
			// FIX-R3-C: the moves land 96 to 160 out, then 64 farther (up to 224 and the footing's shifts), on the line
			// from the base toward the nearest crumb. A fixed id and a flattened, loaded corridor along that whole line keep
			// every step on footing (a random id and the base's box alone left the second step in unloaded land at times).
			UUID player = new UUID(0x32C2L, 0x32C2L);
			flatToward(level, base, nearest, c.pullMax + 64 + 16);
			CrumbRules.Homes homes = new CrumbRules.Homes() {
				@Override
				public Optional<BlockPos> base(UUID p) {
					return p.equals(player) ? Optional.of(base) : Optional.empty();
				}

				@Override
				public boolean nearAny(BlockPos pos, double radius) {
					return pos.distSqr(base) < radius * radius;
				}
			};
			CrumbRules.LIVE.owe(player, l.key(), nearest, 5L);
			helper.assertTrue(CrumbRules.LIVE.pull(level, data, 5L, c, homes, false).contains("night"), "moved by day");
			String r = CrumbRules.LIVE.pull(level, data, 5L, c, homes, true);
			helper.assertTrue(r.contains("moved"), "not moved: " + r);
			Crumb moved = data.line(l.key()).get(last.index());
			double d = Math.hypot(moved.at().getX() - base.getX(), moved.at().getZ() - base.getZ());
			helper.assertTrue(moved.moved() && d >= c.pullMin - 6 && d <= c.pullMax + 6, "moved to " + d + " from the base");
			double ax = nearest.getX() - base.getX();
			double az = nearest.getZ() - base.getZ();
			double off = Math.abs((moved.at().getX() - base.getX()) * az - (moved.at().getZ() - base.getZ()) * ax) / Math.hypot(ax, az);
			helper.assertTrue(off <= 2.0, "off the line toward the crumb by " + off);
			helper.assertTrue(level.getBlockState(last.at()).isAir() && level.getBlockState(moved.at()).equals(was), "not every block moved");
			for (BlockPos cell : moved.cells()) {
				helper.assertTrue(!level.getBlockState(cell).isAir(), "a block missing at " + cell);
			}
			// One a day: owed again the same day, nothing.
			CrumbRules.LIVE.owe(player, l.key(), nearest, 5L);
			CrumbRules.LIVE.pull(level, data, 5L, c, homes, true);
			helper.assertTrue(data.line(l.key()).values().stream().filter(Crumb::moved).count() == 1, "two in a day");
			// The next night: the next far post, 64 farther out; a placed block on its way pushes it along.
			ServerPlayer placer = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
			CrumbRules.LIVE.owe(player, l.key(), nearest, 6L);
			r = CrumbRules.LIVE.pull(level, data, 6L, c, homes, true);
			helper.assertTrue(r.contains("moved"), "the spur's second step: " + r);
			Crumb second = data.line(l.key()).get(far.get(far.size() - 2).index());
			double d2 = Math.hypot(second.at().getX() - base.getX(), second.at().getZ() - base.getZ());
			helper.assertTrue(second.moved() && Math.abs(d2 - (d + 64)) <= 6, "the second step at " + d2 + ", the first at " + d);
			// The line's cap (m = 2 here).
			CrumbRules.LIVE.owe(player, l.key(), nearest, 7L);
			CrumbRules.LIVE.pull(level, data, 7L, c, homes, true);
			helper.assertTrue(data.line(l.key()).values().stream().filter(Crumb::moved).count() == 2, "past the line's cap");
			// Never by a placed block: a fresh line, a block a player placed right where its post would go.
			data.resetRules();
			flat(level, new BoundingBox(x0 - 24, GRASS - 6, z0 + 50, x0 + 680, HIGH, z0 + 78));
			Line l2 = line(prefix + "s16@0,1/A", "s16", x0, z0 + 64, 0.0, 640);
			CrumbIndex.fix(l2);
			List<Crumb> built2 = CrumbFeature.live(level, l2, snapshot(new BlockPos(x0 - 100_000, 0, z0)), c, List.of());
			CrumbData.dropPending();
			built2.forEach(data::add);
			double ux = (nearest.getX() - base.getX()) / Math.hypot(ax, az);
			double uz = (nearest.getZ() - base.getZ()) / Math.hypot(ax, az);
			for (int k = c.pullMin - 8; k <= c.pullMax + 8; k += 4) {
				BlockPos p = new BlockPos((int) Math.floor(base.getX() + 0.5 + ux * k), GRASS + 1, (int) Math.floor(base.getZ() + 0.5 + uz * k));
				level.setBlock(p.east(3), Blocks.COBBLESTONE.defaultBlockState(), FLAGS);
				Services.watch().onPlaced(placer, level, p.east(3), Blocks.COBBLESTONE.defaultBlockState());
			}
			CrumbRules.LIVE.owe(player, l2.key(), nearest, 9L);
			r = CrumbRules.LIVE.pull(level, data, 9L, c, homes, true);
			helper.assertTrue(!r.contains("moved") && data.line(l2.key()).values().stream().noneMatch(Crumb::moved), "moved by a placed block: " + r);
		} finally {
			Plans.forget(prefix);
		}
		helper.succeed();
	}

	/** Asleep (here: the test world under Traces, or the switch), neither rule runs. */
	@GameTest
	public void asleepNeitherRuleRuns(GameTestHelper helper) {
		boolean awake = Remains.awake(helper.getLevel().getServer());
		String r = CrumbRules.LIVE.run(helper.getLevel().getServer(), true);
		helper.assertTrue(awake || r.equals("asleep"), "ran asleep: " + r);
		helper.succeed();
	}

	/**
	 * R3-V: a crumb takes the place of the land's flowers and ground cover as of its grass (the real run's lines in a
	 * cherry grove lost crumbs to pink petals and wildflowers), never of a log, a made block or a torch.
	 */
	@GameTest
	public void aCrumbTakesThePlaceOfFlowersAsOfGrass(GameTestHelper helper) {
		List<String> wrong = new ArrayList<>();
		for (net.minecraft.world.level.block.Block plant : List.of(Blocks.SHORT_GRASS, Blocks.POPPY, Blocks.DANDELION, Blocks.PINK_PETALS, Blocks.WILDFLOWERS,
				Blocks.LEAF_LITTER, Blocks.BUSH, Blocks.FIREFLY_BUSH, Blocks.SHORT_DRY_GRASS, Blocks.SUNFLOWER, Blocks.CACTUS_FLOWER)) {
			if (!CrumbFooting.natural(plant.defaultBlockState())) {
				wrong.add(plant + " is not the land's");
			}
		}
		for (net.minecraft.world.level.block.Block made : List.of(Blocks.OAK_LOG, Blocks.COBBLESTONE, Blocks.TORCH, Blocks.CHEST, Blocks.OAK_PLANKS, Blocks.LAVA)) {
			if (CrumbFooting.natural(made.defaultBlockState())) {
				wrong.add(made + " taken as the land's");
			}
		}
		helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
		helper.succeed();
	}

	/** The feature refuses without a snapshot, switched off, before the spawn is known, without a config. */
	@GameTest
	public void theFeatureBuildsNothingWhenRefused(GameTestHelper helper) {
		Sc32Config c = new Sc32Config();
		helper.assertTrue(CrumbFeature.refusal(null, c) != null, "built with no snapshot");
		helper.assertTrue(CrumbFeature.refusal(new Snapshot(false, Stage.TRACES, BlockPos.ZERO, 1L, 1L, Map.of(), true), c) != null, "built switched off");
		helper.assertTrue(CrumbFeature.refusal(new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 1L, Map.of(), false), c) != null, "built before the spawn");
		helper.assertTrue(CrumbFeature.refusal(new Snapshot(true, Stage.ALONE, BlockPos.ZERO, 1L, 1L, Map.of(), true), null) != null, "built with no config");
		helper.assertTrue(CrumbFeature.refusal(new Snapshot(true, Stage.ALONE, BlockPos.ZERO, 1L, 1L, Map.of(), true), c) == null == Plans.ready(),
				"refused in Alone (D-108: from the world's creation)");
		helper.succeed();
	}

	/**
	 * FIX-R3-C, when asked ({@code -Da1016_02.s32sight=<worlds>}): the land's own share of the sight from one crumb to the
	 * next, over the real noise (no trees: an upper bound the real run's check scales down): from a walker's eye on the
	 * land at random points of each world's land, is a thing {@code h} high standing on the land {@code d} away in a random
	 * direction in view over the heights between? By distance and height; printed. Asserts nothing.
	 */
	@GameTest(environment = "a1016_02:world/sc2_heights", maxTicks = 200)
	public void theLandsShareOfTheSightWhenAsked(GameTestHelper helper) {
		String asked = System.getProperty("a1016_02.s32sight", "");
		if (asked.isEmpty() || asked.equals("false")) {
			helper.succeed();
			return;
		}
		ServerLevel level = helper.getLevel();
		int worlds = asked.equals("true") ? 3 : Integer.parseInt(asked);
		long[] seeds = {SelfCreated2HeightsTests.REAL_SEED, 1L, 77L, 2024L, 42L, 9001L};
		int[] distances = {16, 20, 24, 28, 32, 36, 40, 44, 48, 56};
		int[] heights = {1, 2, 3, 4, 5};
		int[][][] seen = new int[heights.length][distances.length][2];
		Random random = new Random(0x5167L);
		for (int w = 0; w < Math.min(worlds, seeds.length); w++) {
			Sc2RealNoise.World world = Sc2RealNoise.normal(level, seeds[w]);
			com.forzacode.a1016_02.world.gen.Terrain land = world.terrain();
			int points = 0;
			for (int tries = 0; tries < 20_000 && points < 1500; tries++) {
				int x = random.nextInt(-3000, 3000);
				int z = random.nextInt(-3000, 3000);
				if (land.wet(x, z)) {
					continue;
				}
				points++;
				double a = random.nextDouble() * Math.PI * 2;
				double ux = Math.cos(a);
				double uz = Math.sin(a);
				// The eye 3 toward the thing from the crumb's foot, as the real check stands it.
				double ex = x + 0.5 + ux * 3;
				double ez = z + 0.5 + uz * 3;
				double eye = land.ground((int) Math.floor(ex), (int) Math.floor(ez)) + 1 + com.forzacode.a1016_02.core.Gallery.EYE;
				for (int k = 0; k < distances.length; k++) {
					double tx = x + 0.5 + ux * distances[k];
					double tz = z + 0.5 + uz * distances[k];
					int tg = land.ground((int) Math.floor(tx), (int) Math.floor(tz));
					if (land.wet((int) Math.floor(tx), (int) Math.floor(tz))) {
						continue;
					}
					for (int hi = 0; hi < heights.length; hi++) {
						double top = tg + heights[hi] + 0.5;
						boolean clear = true;
						double len = distances[k] - 3;
						for (double s = 1.0; s < len - 1.0 && clear; s += 0.5) {
							double t = s / len;
							double px = ex + (tx - ex) * t;
							double pz = ez + (tz - ez) * t;
							double py = eye + (top - eye) * t;
							clear = py >= land.ground((int) Math.floor(px), (int) Math.floor(pz)) + 1;
						}
						seen[hi][k][1]++;
						seen[hi][k][0] += clear ? 1 : 0;
					}
				}
			}
		}
		List<String> out = new ArrayList<>();
		for (int hi = 0; hi < heights.length; hi++) {
			StringBuilder line = new StringBuilder("32 sight over the land alone, a thing " + heights[hi] + " high:");
			for (int k = 0; k < distances.length; k++) {
				int[] c = seen[hi][k];
				line.append(String.format(java.util.Locale.ROOT, " %d %.0f %%", distances[k], c[1] == 0 ? 0.0 : 100.0 * c[0] / c[1]));
			}
			out.add(line.toString());
		}
		out.forEach(Sc2RealNoise::log);
		helper.succeed();
	}

	/**
	 * The cost when asked ({@code -Da1016_02.s32cost=true}; D-118: a chunk 0.5 ms median, 25 ms worst, a candidate's first
	 * siting aside): worldgen's per-chunk pass over every chunk of six lines' corridors (one of each kind, chunks with no
	 * crumb included), and the runtime pass (sightings, 32b, 32c's watch) for two participants among them. Printed to
	 * {@code build/s32cost.txt}.
	 */
	@GameTest(environment = ENV, maxTicks = 1200)
	public void costWhenAsked(GameTestHelper helper) throws java.io.IOException {
		if (!Boolean.getBoolean("a1016_02.s32cost")) {
			helper.succeed();
			return;
		}
		ServerLevel level = helper.getLevel();
		int x0 = slotX(6);
		Sc32Config c = new Sc32Config();
		Snapshot snap = snapshot(new BlockPos(x0 - 100_000, 0, BASE_Z));
		List<Long> chunkNs = new ArrayList<>();
		List<Long> crumbNs = new ArrayList<>();
		CrumbData data = new CrumbData();
		int k = 0;
		for (String kind : CrumbGalleryKinds.ALL) {
			int z0 = BASE_Z + 64 * k++;
			flat(level, new BoundingBox(x0 - 24, GRASS - 6, z0 - 14, x0 + 680, HIGH, z0 + 14));
			Line l = line("t/cost/" + kind + x0, kind, x0, z0, 0.0, 640);
			for (int cx = (x0 - 8) >> 4; cx <= (x0 + 660) >> 4; cx++) {
				for (int cz = (z0 - 24) >> 4; cz <= (z0 + 24) >> 4; cz++) {
					long t0 = System.nanoTime();
					int n = CrumbFeature.decorate(level, new ChunkPos(cx, cz), snap, c, List.of(l));
					long dt = System.nanoTime() - t0;
					chunkNs.add(dt);
					if (n > 0) {
						crumbNs.add(dt);
					}
				}
			}
		}
		for (int i = 0; i < 64; i++) {
			// What a chunk no line crosses costs: the index's answer, as worldgen meets it (a map read and the reach test).
			long t0 = System.nanoTime();
			CrumbFeature.decorate(level, new ChunkPos((x0 >> 4) + i, (BASE_Z >> 4) + 40), snap, c, List.of());
			chunkNs.add(System.nanoTime() - t0);
		}
		data.drain();
		Collections.sort(chunkNs);
		Collections.sort(crumbNs);
		ServerPlayer a = player(helper, x0 + 300.5, BASE_Z + 2.5, 90.0F);
		ServerPlayer b = player(helper, x0 + 200.5, BASE_Z + 66.5, 90.0F);
		List<Long> ruleNs = new ArrayList<>();
		for (int i = 0; i < 200; i++) {
			long t0 = System.nanoTime();
			CrumbRules.LIVE.sample(level, data, a, 1L, NO_HOMES);
			CrumbRules.LIVE.sample(level, data, b, 1L, NO_HOMES);
			CrumbRules.LIVE.gone(level, data, List.of(a, b), 1L, c);
			ruleNs.add(System.nanoTime() - t0);
		}
		Collections.sort(ruleNs);
		List<String> out = List.of(String.format(java.util.Locale.ROOT,
				"32 a chunk: median %.3f ms, p95 %.3f ms, worst %.2f ms over %d chunks; a chunk with a crumb: median %.3f ms, worst %.2f ms over %d",
				chunkNs.get(chunkNs.size() / 2) / 1e6, chunkNs.get(chunkNs.size() * 95 / 100) / 1e6, chunkNs.getLast() / 1e6, chunkNs.size(),
				crumbNs.get(crumbNs.size() / 2) / 1e6, crumbNs.getLast() / 1e6, crumbNs.size()),
				String.format(java.util.Locale.ROOT, "32 the rules' pass for two participants (every 20 ticks): median %.1f us, worst %.1f us",
						ruleNs.get(ruleNs.size() / 2) / 1e3, ruleNs.getLast() / 1e3));
		java.nio.file.Files.createDirectories(java.nio.file.Path.of("build"));
		java.nio.file.Files.write(java.nio.file.Path.of("build", "s32cost.txt"), out);
		Sc2RealNoise.log(String.join("\n", out));
		helper.succeed();
	}

	// --- the find run's real crumbs (T3, T4 with real lines; T5) ---

	/** T5's tallies over a find run, by era: [lines, lines followable, lines dropped short, crumbs]. */
	static final Map<String, long[]> T5 = new java.util.concurrent.ConcurrentHashMap<>();
	/** Each place's lines' planning times (ns), for the cost line. */
	static final List<Long> PLANNING = Collections.synchronizedList(new ArrayList<>());

	/**
	 * The real lines of a find world's places and of its 19 (their own planner, cut by the noise's model), each crumb
	 * where its footing over the noise puts it in its own chunk (worldgen's rule, the live blocks aside): added to
	 * {@code grid} for T3 and T4, and each line's gaps tallied for T5 under {@code era}.
	 */
	static void real(SelfCreated3FindTests.Grid grid, List<SelfCreated3FindTests.Place> places, Sc2RealNoise.World world, String era, BlockPos spawn,
			int lineFrom, int lineMin, int lineMax) {
		Sc32Config c = new Sc32Config();
		CrumbFooting.Ground ground = CrumbFooting.Ground.noise(world.terrain());
		Sc19Config c19 = new Sc19Config();
		c19.startMin = lineFrom;
		c19.lengthMin = lineMin;
		c19.lengthMax = lineMax;
		// FIX-R3-E: 19 as worldgen lays it out, kept clear of the places.
		List<LinePlan.Segment> segments = SelfCreated2LineTests.clearOf(LinePlan.of(world.seed(), 7L, c19, world.minY(), world.maxY()), places, c19);
		List<From> froms = new ArrayList<>();
		for (SelfCreated3FindTests.Place p : places) {
			froms.add(new From(p.kind(), p.kind() + "@" + p.chunk().x() + "," + p.chunk().z(), p.x(), p.z(), p.box(),
					CrumbLines.mix(world.seed(), p.chunk().pack()), null));
		}
		for (LinePlan.Segment s : segments) {
			if (s.gapWidth() > 0) {
				froms.add(CrumbIndex.wallFrom(s));
			}
		}
		long[] t = T5.computeIfAbsent(era, k -> new long[4]);
		// Each place's lines on the common pool (the noise is read per thread); one footing a spot, shared by the cut and T5.
		List<List<int[]>> found = froms.parallelStream().map(f -> {
			List<Box> others = new ArrayList<>();
			for (SelfCreated3FindTests.Place o : places) {
				if (!o.box().equals(f.own()) && Math.abs(o.x() - f.x()) < 1_000 && Math.abs(o.z() - f.z()) < 1_000) {
					others.add(Box.of(o.box()));
				}
			}
			if (!f.kind().equals("s19")) {
				for (LinePlan.Segment s : segments) {
					others.add(Box.of(s.box()));
				}
			}
			others.addAll(CrumbIndex.villages(world.terrain(), world.structures(), f.x(), f.z(), c.lineMax + CrumbIndex.VILLAGE_REACH));
			Map<Long, Optional<CrumbFooting.Found>> memo = new HashMap<>();
			java.util.function.Function<Spot, Optional<CrumbFooting.Found>> foot = s -> memo.computeIfAbsent(ChunkPos.pack(s.x(), s.z()) * 3 + s.tier().ordinal(),
					k -> Optional.ofNullable(CrumbFooting.find(ground, s, new ChunkPos(s.x() >> 4, s.z() >> 4))));
			long t0 = System.nanoTime();
			List<Line> lines = CrumbLines.plan(f, others, spawn.getX(), spawn.getZ(), c, world.seed(), 7L, s -> foot.apply(s).isPresent());
			PLANNING.add(System.nanoTime() - t0);
			// Round 4: one line a place at most, for the share the config gives, none for 19.
			int planned = f.fixed() != null || c.linesPerPlace <= 0 || !CrumbLines.chosen(f.seed(), c.lineShare) ? 0 : 1;
			List<int[]> out = new ArrayList<>();
			// [0] a line's tally row: lines 1, followable, dropped, crumbs; then the crumbs' points.
			long dropped = planned - lines.size();
			out.add(new int[] {0, 0, (int) dropped, 0});
			for (Line l : lines) {
				List<int[]> placed = new ArrayList<>();
				for (Spot s : l.spots()) {
					Optional<CrumbFooting.Found> at = foot.apply(s);
					if (at.isPresent()) {
						placed.add(new int[] {s.d(), s.tier().ordinal()});
						out.add(new int[] {1, at.get().x(), at.get().z()});
					}
				}
				boolean ok = !placed.isEmpty();
				int last = 0;
				for (int i = 0; i < placed.size() && ok; i++) {
					Tier tier = Tier.values()[placed.get(i)[1]];
					int first = l.sparse() ? l.firstFrom() + CrumbLines.FIRST_JITTER : CrumbLines.FIRST;
					int allowed = i == 0 ? first + l.maxGap(Tier.NEAR) + ownSpan(l) : l.maxGap(tier);
					ok = placed.get(i)[0] - last <= allowed;
					last = placed.get(i)[0];
				}
				out.add(new int[] {1, ok ? 1 : 0, 0, placed.size(), 0});
			}
			return out;
		}).toList();
		synchronized (t) {
			for (List<int[]> rows : found) {
				for (int[] r : rows) {
					if (r.length == 3) {
						grid.add(r[1], r[2]);
					} else {
						t[0] += r[0];
						t[1] += r[1];
						t[2] += r[2];
						t[3] += r[3];
					}
				}
			}
		}
	}

	/** How far the line runs in its own place's box before its first crumb (its place stands there). */
	private static int ownSpan(Line l) {
		int span = 0;
		for (int d = 0; d < l.length(); d += 4) {
			if (l.inOwn((int) Math.floor(l.x() + 0.5 + l.ux() * d), (int) Math.floor(l.z() + 0.5 + l.uz() * d), CrumbLines.OWN_MARGIN)) {
				span = d;
			}
		}
		return span;
	}

	/** T5's lines and the planning cost for the find run's report (and forgets them). */
	static List<String> t5Summary() {
		List<String> out = new ArrayList<>();
		for (Map.Entry<String, long[]> e : new java.util.TreeMap<>(T5).entrySet()) {
			long[] t = e.getValue();
			out.add(String.format(java.util.Locale.ROOT, "T5 %s: %d lines, %.1f %% followable to their place, %d dropped short, %.1f crumbs a line",
					e.getKey(), t[0], t[0] == 0 ? 0 : 100.0 * t[1] / t[0], t[2], t[0] == 0 ? 0 : (double) t[3] / t[0]));
		}
		List<Long> ns = new ArrayList<>(PLANNING);
		Collections.sort(ns);
		if (!ns.isEmpty()) {
			out.add(String.format(java.util.Locale.ROOT, "32 planning one place's lines over the noise (once a world): median %.2f ms, worst %.1f ms over %d",
					ns.get(ns.size() / 2) / 1e6, ns.getLast() / 1e6, ns.size()));
		}
		T5.clear();
		PLANNING.clear();
		return out;
	}
}

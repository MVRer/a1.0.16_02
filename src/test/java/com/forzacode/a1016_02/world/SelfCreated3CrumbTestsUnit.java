package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreated3CrumbTests.*;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.kit.Plans;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbIndex;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Box;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.From;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Line;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Spot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines.Tier;
import com.forzacode.a1016_02.world.sc2.s32.CrumbLines;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Cell;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes.Foot;
import com.forzacode.a1016_02.world.sc2.s32.CrumbShapes;
import com.forzacode.a1016_02.world.sc2.s32.Sc32Config;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3CrumbTests} (no world needed). */
class SelfCreated3CrumbTestsUnit {
	/**
	 * Line A runs toward the world spawn and B and C turn 100 to 140 degrees from it, each at most {@code c} long; A
	 * stops short of the spawn's clearance and is dropped under 128; any line stops short of another place's box;
	 * {@code a} caps the count; 19's two run square to the wall, 512 long.
	 */
	@Test
	void linesRunTowardTheSpawnAndTurnedAndStopShortOfPlacesAndTheSpawn() {
		Sc32Config c = new Sc32Config();
		List<Line> lines = CrumbLines.plan(from("s16", 10_000, 0), List.of(), 0, 0, c, 1L, 2L, null);
		assertTrue(lines.size() == 3, "lines: " + lines.size());
		assertTrue(turn(lines.get(0).angle(), Math.PI) < 0.5, "A does not run toward the spawn: " + degrees(lines.get(0).angle()));
		for (Line l : lines.subList(1, 3)) {
			double t = turn(l.angle(), lines.get(0).angle());
			assertTrue(t >= 99.5 && t <= 140.5, "B or C turned " + t);
		}
		assertTrue(turn(lines.get(1).angle(), lines.get(2).angle()) > 70, "B and C on the same side");
		for (Line l : lines) {
			assertTrue(l.length() == c.lineMax, "a free line " + l.length() + " long");
			assertTrue(l.key().endsWith("/" + (char) ('A' + lines.indexOf(l))), "key " + l.key());
		}
		// Near the spawn: A stops short of its clearance.
		List<Line> near = CrumbLines.plan(from("s17", 600, 0), List.of(), 0, 0, c, 1L, 2L, null);
		Line a = near.getFirst();
		assertTrue(a.key().endsWith("/A") && a.length() <= 600 - c.spawnClear && a.length() >= 600 - c.spawnClear - 40, "A near the spawn: " + a.length());
		for (Line l : near) {
			for (Spot s : l.spots()) {
				assertTrue(Math.hypot(s.x(), s.z()) >= c.spawnClear, "a crumb inside the spawn's clearance at " + s.x() + " " + s.z());
			}
		}
		// Too near: A under 128 is dropped.
		List<Line> tooNear = CrumbLines.plan(from("s17", 340, 0), List.of(), 0, 0, c, 1L, 2L, null);
		assertTrue(tooNear.stream().noneMatch(l -> l.key().endsWith("/A")), "a short A kept");
		// Another place's box across A at 300: A stops short of it.
		List<Line> blocked = CrumbLines.plan(from("s18", 10_000, 0), List.of(new Box(9_690, -40, 9_710, 40)), 0, 0, c, 1L, 2L, null);
		Line ba = blocked.getFirst();
		assertTrue(ba.key().endsWith("/A") && ba.length() <= 290 - CrumbLines.STOP_MARGIN && ba.length() >= 200, "A past a box: " + ba.length());
		for (Spot s : ba.spots()) {
			assertTrue(s.x() > 9_710 + CrumbLines.STOP_MARGIN - 8, "a crumb at the other place: " + s.x());
		}
		// The count.
		c.linesPerPlace = 1;
		assertTrue(CrumbLines.plan(from("s20", 10_000, 0), List.of(), 0, 0, c, 1L, 2L, null).size() == 1, "a = 1 not held");
		c.linesPerPlace = 3;
		// 19's: square to the wall, both ways, 512.
		From wall = new From("s19", "s19@EAST", 800, 0, new BoundingBox(600, -60, 0, 1400, 200, 0), 9L, new double[] {Math.PI / 2, -Math.PI / 2});
		List<Line> two = CrumbLines.plan(wall, List.of(), 0, 0, c, 1L, 2L, null);
		assertTrue(two.size() == 2 && two.stream().allMatch(l -> l.length() == CrumbLines.WALL_LINE), "19's lines: " + two.size());
		assertTrue(turn(two.get(0).angle(), two.get(1).angle()) > 179, "19's lines not opposite");
	}

	/**
	 * The near tier every 16 from 64 to 192 and the mid every 24 to 384, dead straight; the far from 384 every 32 give or
	 * take 4 (FIX-R3-C: the defaults closer for the sight on real land; version 1 lines took 8), at most 6 aside; a light on
	 * every other far one, glowstone on every second mid (version 1: every third); none in its own place's box.
	 */
	@Test
	void theTiersStandAtTheirSpacingNearAndMidDeadStraight() {
		Line l = line("t/tiers", "s17", 0, 0, Math.toRadians(30), 640);
		List<Spot> spots = l.spots();
		List<Integer> near = new ArrayList<>();
		List<Integer> mid = new ArrayList<>();
		List<Spot> far = new ArrayList<>();
		for (Spot s : spots) {
			switch (s.tier()) {
				case NEAR -> near.add(s.d());
				case MID -> mid.add(s.d());
				case FAR -> far.add(s);
			}
			double along = s.x() * l.ux() + s.z() * l.uz();
			double across = -s.x() * l.uz() + s.z() * l.ux();
			assertTrue(Math.abs(along - s.d()) <= 1.5, "off its distance: " + s);
			assertTrue(s.tier() == Tier.FAR ? Math.abs(across) <= CrumbLines.FAR_ACROSS + 1 : Math.abs(across) <= 1, "aside: " + s + " " + across);
		}
		assertTrue(near.equals(List.of(64, 80, 96, 112, 128, 144, 160, 176)), "near " + near);
		assertTrue(mid.equals(List.of(192, 216, 240, 264, 288, 312, 336, 360)), "mid " + mid);
		assertTrue(far.size() >= 7 && far.getFirst().d() >= 384 && far.getLast().d() <= 640, "far " + far.size());
		for (int i = 1; i < far.size(); i++) {
			int gap = far.get(i).d() - far.get(i - 1).d();
			assertTrue(gap >= 32 - 2 * CrumbLines.FAR_WOBBLE_V2 && gap <= 32 + 2 * CrumbLines.FAR_WOBBLE_V2, "far gap " + gap);
		}
		assertTrue(far.get(0).lit() && !far.get(1).lit() && far.get(2).lit(), "the far lights are not every other one");
		// Version 2 (FIX-R3-C, R3A-7): every second mid crumb crowned; a line fixed at version 1 keeps every third.
		long crowned = spots.stream().filter(Spot::crowned).count();
		assertTrue(crowned == 4 && spots.stream().filter(s -> s.tier() == Tier.MID).findFirst().get().crowned(), "crowned " + crowned);
		Line v1 = new Line(l.key(), l.kind(), l.x(), l.z(), l.angle(), l.length(), 1, l.seed(), l.own(), l.tiers());
		long crownedV1 = v1.spots().stream().filter(Spot::crowned).count();
		assertTrue(crownedV1 == 3, "version 1 crowned " + crownedV1);
		for (int i = 1; i < spots.size(); i++) {
			assertTrue(spots.get(i).index() > spots.get(i - 1).index() && spots.get(i).d() > spots.get(i - 1).d(), "not in order");
		}
		// Its own box: a line back over its place leaves those out.
		Line back = new Line("t/own", "s16", 0, 0, 0.0, 640, 1, 5L, new int[] {40, -30, 200, 30}, l.tiers());
		assertTrue(back.spots().stream().noneMatch(s -> s.x() >= 36 && s.x() <= 204), "a crumb in its own box");
		assertTrue(back.spots().getFirst().d() > 200, "the first crumb past its box is at " + back.spots().getFirst().d());
	}

	/**
	 * Each place's crumbs by tier, in the first versions' blocks: 16 a brick, a brick step two high, a brick pyramid with
	 * glowstone at its top; 17 a bookshelf, a cobblestone pillar under a bookshelf, his 2 x 2 lit in a 4 x 4 of cobblestone;
	 * 18 a bare trunk, a pillar of the land's stone five high, a cube of it with glowstone in its top; 19 obsidian one, two,
	 * three high (glowstone on the last); 20 the first night's dirt pillar and torch, a raised grass floor with a cobblestone
	 * block and torch, a plank hut with one glass block, its doorway toward the place, a torch inside. Over deep water the
	 * mid and near stand on a cobblestone pillar from the floor; 16d's near lights the sea round it. No mossy cobblestone,
	 * no wall torch, anywhere.
	 */
	@Test
	void eachKindsCrumbsAreItsOwnOldBlocksByTier() {
		Mc.boot();
		int[] grounds9 = new int[9];
		java.util.Arrays.fill(grounds9, 10);
		int[] grounds25 = new int[25];
		java.util.Arrays.fill(grounds25, 10);
		BlockState stone = Blocks.ANDESITE.defaultBlockState();
		BlockState log = Blocks.SPRUCE_LOG.defaultBlockState();
		Foot dry = new Foot(0, 10, 0, 10, stone, log, grounds25);
		Map<String, Map<Tier, Map<Block, Integer>>> want = Map.of(
				"s16", Map.of(Tier.FAR, Map.of(Blocks.BRICKS, 2, Blocks.REDSTONE_TORCH, 1), Tier.MID, Map.of(Blocks.BRICKS, 9, Blocks.GLOWSTONE, 1), Tier.NEAR,
						Map.of(Blocks.BRICKS, 34, Blocks.GLOWSTONE, 1)),
				"s17", Map.of(Tier.FAR, Map.of(Blocks.BOOKSHELF, 2, Blocks.REDSTONE_TORCH, 1), Tier.MID, Map.of(Blocks.COBBLESTONE, 3, Blocks.BOOKSHELF, 1,
						Blocks.GLOWSTONE, 1), Tier.NEAR, Map.of(Blocks.COBBLESTONE, 12, Blocks.AIR, 8, Blocks.GLOWSTONE, 4)),
				"s18", Map.of(Tier.MID, Map.of(Blocks.ANDESITE, 5, Blocks.GLOWSTONE, 1), Tier.NEAR, Map.of(Blocks.ANDESITE, 26, Blocks.GLOWSTONE, 1)),
				"s19", Map.of(Tier.FAR, Map.of(Blocks.OBSIDIAN, 2), Tier.MID, Map.of(Blocks.OBSIDIAN, 2, Blocks.GLOWSTONE, 1), Tier.NEAR,
						Map.of(Blocks.OBSIDIAN, 3, Blocks.GLOWSTONE, 1)),
				"s20", Map.of(Tier.FAR, Map.of(Blocks.DIRT, 3, Blocks.TORCH, 1), Tier.MID, Map.of(Blocks.GRASS_BLOCK, 8, Blocks.COBBLESTONE, 1, Blocks.TORCH, 1)));
		for (Map.Entry<String, Map<Tier, Map<Block, Integer>>> e : want.entrySet()) {
			for (Map.Entry<Tier, Map<Block, Integer>> t : e.getValue().entrySet()) {
				List<Cell> cells = CrumbShapes.cells(spotOf(e.getKey(), t.getKey(), 0), dry);
				assertTrue(own(cells).equals(t.getValue()), e.getKey() + " " + t.getKey() + ": " + own(cells));
			}
		}
		// 18's bare trunk: 3 to 5 of the biome's logs, its light on the ground beside it toward the place.
		Map<Block, Integer> trunk = own(CrumbShapes.cells(spotOf("s18", Tier.FAR, 0), dry));
		assertTrue(trunk.getOrDefault(Blocks.SPRUCE_LOG, 0) >= 3 && trunk.getOrDefault(Blocks.SPRUCE_LOG, 0) <= 5 && trunk.get(Blocks.REDSTONE_TORCH) == 1,
				"18 far " + trunk);
		assertTrue(CrumbShapes.cells(spotOf("s18", Tier.FAR, 0), dry).stream().anyMatch(c -> c.state().is(Blocks.REDSTONE_TORCH)
				&& c.pos().equals(new BlockPos(-1, 11, 0))), "18's light not beside it toward the place");
		// A far crumb without its light (every other one); version 2's one-block far things stand two (FIX-R3-C), version 1's one.
		assertTrue(own(CrumbShapes.cells(spotOf("s16", Tier.FAR, 1), dry)).equals(Map.of(Blocks.BRICKS, 2)), "the second far one is lit");
		Spot old = spotOf("s17", Tier.FAR, 1);
		Line oldLine = new Line(old.line().key(), old.line().kind(), old.line().x(), old.line().z(), old.line().angle(), old.line().length(), 1, old.line().seed(),
				old.line().own(), old.line().tiers());
		Spot v1 = oldLine.spots().stream().filter(sp -> sp.tier() == Tier.FAR && sp.k() == 1).findFirst().orElseThrow();
		assertTrue(own(CrumbShapes.cells(v1, dry)).equals(Map.of(Blocks.BOOKSHELF, 1)), "version 1's far bookshelf: " + own(CrumbShapes.cells(v1, dry)));
		// 20's hut: walls and roof of planks, one glass, its doorway toward the place (west), a torch inside.
		List<Cell> hut = CrumbShapes.cells(spotOf("s20", Tier.NEAR, 0), dry);
		Map<Block, Integer> h = own(hut);
		assertTrue(h.get(Blocks.OAK_PLANKS) == 7 + 6 + 9 && h.get(Blocks.GLASS) == 1 && h.get(Blocks.TORCH) == 1, "20's hut " + h);
		assertTrue(hut.stream().anyMatch(c -> c.own() && c.state().isAir() && c.pos().equals(new BlockPos(-1, 11, 0))), "the doorway not toward the place");
		assertTrue(hut.stream().anyMatch(c -> c.own() && c.state().is(Blocks.GLASS) && c.pos().equals(new BlockPos(1, 12, 0))), "the glass not opposite");
		// Over deep water: the pillar from the floor.
		Foot wet = new Foot(0, 0, 0, 9, stone, log, grounds9);
		for (String kind : List.of("s16", "s17", "s18", "s19", "s20")) {
			for (Tier tier : List.of(Tier.MID, Tier.NEAR)) {
				List<Cell> cells = CrumbShapes.cells(spotOf(kind, tier, 1), wet);
				long cobble = cells.stream().filter(c -> c.own() && c.state().is(Blocks.COBBLESTONE) && c.pos().getX() == 0 && c.pos().getZ() == 0).count();
				assertTrue(cobble >= 8 && CrumbShapes.pillar(kind, tier, true), kind + " " + tier + " in water: " + cobble + " cobblestone");
			}
			assertTrue(!CrumbShapes.allowsWater(kind, Tier.FAR), kind + "'s far one allowed in water");
		}
		assertTrue(CrumbShapes.allowsWater("s16d", Tier.FAR), "16d's far one not allowed in water");
		List<Cell> sea = CrumbShapes.cells(spotOf("s16d", Tier.NEAR, 0), wet);
		assertTrue(sea.stream().filter(c -> c.state().is(Blocks.LIGHT) && c.state().getValue(LightBlock.WATERLOGGED)).count() == 8
				&& sea.stream().anyMatch(c -> c.state().is(Blocks.GLOWSTONE) && c.pos().getY() == 10), "16d's lit sea");
		// Never the shrine or t0rch's wall torch.
		for (String kind : CrumbGalleryKinds.ALL) {
			for (Tier tier : Tier.values()) {
				for (int k = 0; k < 3; k++) {
					for (Foot f : List.of(dry, wet)) {
						for (Cell c : CrumbShapes.cells(spotOf(kind, tier, Math.min(k, tier == Tier.NEAR ? 7 : 2)), f)) {
							assertTrue(!c.state().is(Blocks.MOSSY_COBBLESTONE) && !(c.state().getBlock() instanceof WallTorchBlock), kind + " uses " + c.state());
						}
					}
				}
			}
		}
	}

	/**
	 * A line is fixed the first time it builds (R12-2): its tag round-trips; a later layout of the same line (another
	 * length, other spacings) is not taken, the fixed one is; the places' lines come back with the fixed one in place.
	 */
	@Test
	void aLineIsFixedTheFirstTimeItBuildsAndKeepsItsLayout() {
		String prefix = CrumbLines.prefix(0x32F1L + BASE_X, 7L);
		String key = prefix + "s17@1,2/A";
		Line first = new Line(key, "s17", 100, 200, 1.25, 600, CrumbLines.VERSION, 77L, new int[] {1, 2, 3, 4}, new int[] {192, 384, 16, 32, 56});
		try {
			assertTrue(Line.fromTag(key, first.toTag()).equals(first), "the tag does not round-trip");
			assertTrue(CrumbIndex.fix(first).equals(first), "the first fix is not the one in force");
			Line later = new Line(key, "s17", 100, 200, 1.25, 400, CrumbLines.VERSION + 1, 77L, new int[] {1, 2, 3, 4}, new int[] {160, 320, 20, 40, 64});
			assertTrue(CrumbIndex.fix(later).equals(first), "a later layout replaced the fixed one");
			assertTrue(first.equals(CrumbIndex.fixed(key)), "the fixed one is not read back");
			Snapshot s = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 0x32F1L + BASE_X, 7L, Map.of(), true);
			Line b = new Line(prefix + "s17@1,2/B", "s17", 100, 200, 3.0, 640, CrumbLines.VERSION, 78L, new int[] {1, 2, 3, 4}, first.tiers());
			Method m = new Method();
			List<Line> lines = m.withFixed(List.of(later, b), s);
			assertTrue(lines.size() == 2 && lines.get(0).equals(first) && lines.get(1).equals(b), "the fixed one not in its place: " + lines);
		} finally {
			Plans.forget(prefix);
		}
	}
}

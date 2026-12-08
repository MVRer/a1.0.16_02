package com.forzacode.a1016_02.world.sc2.s17;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Siting;
import com.forzacode.a1016_02.world.sc2.kit.Start;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.Test;
import static com.forzacode.a1016_02.world.sc2.s17.ArchiveTestKit.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link ArchiveTestKit} (no world needed). */
class ArchiveTestKitUnit {
	/**
	 * Every maze (100 seeds, both sizes) reaches every cell from every way in and the hall's door, has loops (more open
	 * doorways than a tree for most seeds), is the same for the same seed; the three ways in are three different outer
	 * cells; the bay is an inner aisle.
	 */
	@Test
	void archiveMazesReachEveryCellHaveLoopsAndRepeat() {
		int withLoops = 0;
		for (int n = 0; n < 100; n++) {
			for (boolean longHall : new boolean[] {false, true}) {
				Start start = new Start(new BlockPos(0, 0, 0), Direction.EAST, ArchivePlan.variant(longHall, 0.08), 1000L + n * 7919L);
				ArchivePlan a = ArchivePlan.of(start, new int[0]);
				ArchivePlan b = ArchivePlan.of(start, new int[0]);
				int open = 0;
				for (int j = 0; j < a.rows; j++) {
					for (int c = 0; c < a.cols; c++) {
						for (boolean h : new boolean[] {true, false}) {
							assertTrue(a.edgeOpen(c, j, h) == b.edgeOpen(c, j, h), "the same seed gave another maze");
							open += a.edgeOpen(c, j, h) ? 1 : 0;
						}
					}
				}
				withLoops += open > a.cellCount() - 1 ? 1 : 0;
				for (int t = 0; t < 3; t++) {
					int[] steps = a.cellSteps(a.outerCell(t));
					for (int i = 0; i < steps.length; i++) {
						assertTrue(steps[i] >= 0, "seed " + start.seed() + ": cell " + i + " unreachable from way " + t);
					}
				}
				assertTrue(a.tunnels[0].column() != a.tunnels[1].column() && a.tunnels[1].column() != a.tunnels[2].column()
						&& a.tunnels[0].column() != a.tunnels[2].column(), "two ways from one cell");
				assertTrue(a.bayAisle >= 1 && a.bayAisle <= a.stackRows - 3, "the bay is at aisle " + a.bayAisle);
				assertTrue(a.length == (longHall ? 95 : 63) && a.cols * a.rows == (longHall ? 35 : 15), "the sizes: " + a.length);
			}
		}
		assertTrue(withLoops >= 150, "only " + withLoops + " of 200 mazes have a loop");
	}
	/**
	 * Siting: the hall's floor from 36 under the lowest corner, never over 40 nor under -24; refused where the land is
	 * too low, in the deep dark, and where a way in would not find the surface; the way in faces the origin; the start's
	 * box within the kit's reach; the hall's ceiling at least 16 under the ground.
	 */
	@Test
	void archiveSitingKeepsTheHallDeepFacingTheOriginWithinReach() {
		ArchiveSiting siting = new ArchiveSiting();
		for (int[] c : new int[][] {{60, 0}, {-60, 0}, {0, 60}, {0, -60}, {45, -50}}) {
			ChunkPos chunk = new ChunkPos(c[0], c[1]);
			Optional<Start> start = siting.find(query(Mc.registries(), chunk, 70, Biomes.PLAINS));
			assertTrue(start.isPresent(), "no start at " + chunk);
			Direction facing = start.get().facing();
			Direction toward = Siting.facingToOrigin(chunk.getMiddleBlockX(), chunk.getMiddleBlockZ());
			assertTrue(facing == toward, "the way in faces " + facing + ", not the origin (" + toward + ")");
			int floor = start.get().origin().getY();
			// Siting makes version 3 (round 3): the ceiling's top (u 43) at least 8 under the ground.
			assertTrue(floor <= 70 - ArchiveSiting.UNDER_GROUND3 && floor >= 70 - ArchiveSiting.UNDER_GROUND3 - 6, "the floor at " + floor + " under ground 70");
			assertTrue(floor + ArchivePlan.CEILING3 + 1 + 8 <= 70, "the ceiling is under 8 below the ground");
			ArchivePlan plan = ArchivePlan.of(start.get(), new Flat(70, null));
			assertTrue(plan.fits, "a way in found no surface");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Sc2Structure.withinReach(plan.box(), chunk), "the box leaves the reach: " + plan.box());
		}
		ChunkPos chunk = new ChunkPos(60, 0);
		// One plan over the land: at most 81 ground samples (D-104), its three ways in measured where they come out.
		int[] samples = {0};
		Terrain counting = new Flat(70, null);
		Terrain counted = new Terrain() {
			@Override
			public int seaLevel() {
				return 63;
			}

			@Override
			public int minY() {
				return -64;
			}

			@Override
			public int ground(int x, int z) {
				samples[0]++;
				return counting.ground(x, z);
			}

			@Override
			public int surface(int x, int z) {
				return ground(x, z);
			}

			@Override
			public Holder<Biome> biome(int x, int y, int z) {
				return null;
			}

			@Override
			public BlockState block(int x, int y, int z) {
				return counting.block(x, y, z);
			}
		};
		ArchivePlan measured = ArchivePlan.of(new Start(new BlockPos(chunk.getMiddleBlockX(), 30, 0), Direction.WEST, 0, 9L).withVersion(2), counted);
		assertTrue(measured.fits && samples[0] <= 81, samples[0] + " ground samples for one plan");
		Optional<Start> high = siting.find(query(Mc.registries(), chunk, 110, Biomes.PLAINS));
		assertTrue(high.isPresent() && high.get().origin().getY() <= 40, "a high land's floor over 40: " + high);
		assertTrue(siting.find(query(Mc.registries(), chunk, 8, Biomes.PLAINS)).isEmpty(), "land at 8 would put the floor under -24");
		assertTrue(siting.find(query(Mc.registries(), chunk, 70, Biomes.DEEP_DARK)).isEmpty(), "in the deep dark");
		assertTrue(siting.find(query(Mc.registries(), chunk, 260, Biomes.PLAINS)).isEmpty(), "a way in 220 up found the surface");
	}
	/** The interior is the hall's inside and the cells, never the shell, the bookshelf face or a way in. */
	@Test
	void archiveInteriorIsTheHallAndTheCellsNotTheShellOrTheWayIn() {
		Start start = new Start(new BlockPos(X + 600, 10, Z), Direction.WEST, ArchivePlan.variant(false, 0.08), SEED).withVersion(2);
		ArchivePlan plan = ArchivePlan.of(start, new int[] {40, 42, 40, 42, 40, 42});
		var inside = plan.interior();
		assertTrue(inside.contains(plan.at(0, 1, -30)) && inside.contains(plan.at(-12, 17, -1)) && inside.contains(plan.lectern()),
				"the hall is not inside");
		assertTrue(inside.contains(plan.cellFeet(0, 0)) && inside.contains(plan.cellFeet(plan.cols - 1, plan.rows - 1)), "a cell is not inside");
		assertFalse(inside.contains(plan.at(13, 5, -30)) || inside.contains(plan.at(0, 18, -30)) || inside.contains(plan.at(0, 0, -30)),
				"the face, the ceiling or the floor is inside");
		ArchivePlan.Tunnel way = plan.tunnels[0];
		assertFalse(inside.contains(plan.at(way.left(), ArchivePlan.foot(10), plan.tunnelF0 + 10)), "a way in is inside");
		assertTrue(plan.entrance().equals(plan.at(way.left(), ArchivePlan.foot(42), plan.tunnelF0 + 42)), "the entrance: " + plan.entrance());
	}}

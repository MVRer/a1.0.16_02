package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static com.forzacode.a1016_02.world.WorldGameTests.*;

import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.SiteType;
import com.forzacode.a1016_02.world.gen.AreaScars;
import com.forzacode.a1016_02.world.gen.ScarPlan;
import com.forzacode.a1016_02.world.gen.ScarPlanner;
import com.forzacode.a1016_02.world.live.NewScarPlacer;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link WorldGameTests} (no world needed). */
class WorldGameTestsUnit {
	@Test
	void staleMeansVisitedAndLeftForDays() {
		int away = ModConfig.pacing().newScarAwayDays;
		assertFalse(NewScarPlacer.stale(-1, TODAY, away), "a chunk never visited counts as stale");
		assertFalse(NewScarPlacer.stale(TODAY, TODAY, away), "a chunk visited today counts as stale");
		assertFalse(NewScarPlacer.stale(TODAY - away + 1, TODAY, away), "a chunk left less than newScarAwayDays ago counts as stale");
		assertTrue(NewScarPlacer.stale(TODAY - away, TODAY, away), "a chunk left exactly newScarAwayDays ago is not stale");
		assertTrue(NewScarPlacer.stale(0, TODAY, away), "a chunk left long ago is not stale");
	}

	@Test
	void areaColumnsEndOnSharpLines() {
		AreaScars.Area dead = new AreaScars.Area(ScarKind.DEAD_MOUNTAIN, 0, 0, 10, 70, false);
		assertTrue(dead.contains(3, 4, 70), "a column on the line is alive");
		assertFalse(dead.contains(3, 4, 69), "a column below the line died");
		assertFalse(dead.contains(8, 8, 90), "a column outside the circle died");
		AreaScars.Area bare = new AreaScars.Area(ScarKind.BARE_FOREST, 0, 0, 10, Integer.MIN_VALUE, false);
		assertTrue(bare.contains(6, 8, -40), "a bare forest has no level line");
		assertTrue(bare.touches(new ChunkPos(0, 0), 0) && !bare.touches(new ChunkPos(3, 3), 0), "touches is wrong");
	}

	/**
	 * A dead mountain's site exists from the first of its chunks to be decorated (atmosphere's spawn rule keeps
	 * worldgen animals off it from the start), not only once its center chunk generates; its cross on the peak is
	 * still recorded only where the cross stands.
	 */
	@Test
	void deadMountainSiteFromAnyOfItsChunks() {
		AreaScars.Area area = new AreaScars.Area(ScarKind.DEAD_MOUNTAIN, 1000, 1000, 60, 90, false);
		BlockPos center = new BlockPos(1000, 121, 1000);
		BlockPos crossBase = new BlockPos(1000, 121, 1000);
		ScarPlan mountain = new ScarPlan(ScarKind.DEAD_MOUNTAIN, center, 60, null, area,
				List.of(ScarPlan.SiteMark.of(SiteType.DEAD_MOUNTAIN, center, 60), ScarPlan.SiteMark.of(SiteType.CROSS, crossBase, 4)));
		ChunkPos edge = ChunkPos.containing(new BlockPos(1000 + 55, 0, 1000));
		ChunkPos outside = ChunkPos.containing(new BlockPos(1000 + 90, 0, 1000 + 90));
		assertFalse(edge.contains(center), "the edge chunk holds the center");

		List<ScarPlan.SiteMark> atEdge = ScarPlanner.areaSitesFor(List.of(mountain), edge, List.of());
		assertTrue(atEdge.size() == 1 && atEdge.getFirst().type() == SiteType.DEAD_MOUNTAIN && atEdge.getFirst().pos().equals(center)
				&& atEdge.getFirst().size() == 60, "an edge chunk of the mountain does not record its site: " + atEdge);
		assertTrue(ScarPlanner.areaSitesFor(List.of(mountain), outside, List.of()).isEmpty(), "a chunk off the mountain records a site");
		List<ScarPlan.SiteMark> atCenter = ScarPlanner.areaSitesFor(List.of(mountain), ChunkPos.containing(center), List.of());
		assertTrue(atCenter.stream().filter(m -> m.type() == SiteType.DEAD_MOUNTAIN).count() == 1
				&& atCenter.stream().anyMatch(m -> m.type() == SiteType.CROSS), "the center chunk records " + atCenter);

		// A bare forest still records its grove only in the chunk that holds it, at the nearest trunk.
		AreaScars.Area bare = new AreaScars.Area(ScarKind.BARE_FOREST, 1000, 1000, 60, Integer.MIN_VALUE, false);
		ScarPlan forest = new ScarPlan(ScarKind.BARE_FOREST, center, 60, null, bare,
				List.of(new ScarPlan.SiteMark(SiteType.BARE_GROVE, center, 60, null, true)));
		assertTrue(ScarPlanner.areaSitesFor(List.of(forest), edge, List.of()).isEmpty(), "a bare forest's edge chunk records its grove");
		BlockPos trunk = center.offset(2, 0, 1);
		List<ScarPlan.SiteMark> grove = ScarPlanner.areaSitesFor(List.of(forest), ChunkPos.containing(center), List.of(trunk));
		assertTrue(grove.size() == 1 && grove.getFirst().pos().equals(trunk), "the grove is not at its nearest trunk: " + grove);
	}
}

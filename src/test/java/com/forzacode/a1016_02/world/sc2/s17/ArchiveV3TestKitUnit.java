package com.forzacode.a1016_02.world.sc2.s17;

import java.util.Optional;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.gen.Terrain;
import com.forzacode.a1016_02.world.sc2.kit.Heights;
import com.forzacode.a1016_02.world.sc2.kit.Siting;
import com.forzacode.a1016_02.world.sc2.kit.Start;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests moved down from {@code SelfCreated3ArchiveTests} (bodies in {@link ArchiveV3TestKit}): version 3's plan and
 * siting need no world, only the vanilla biomes. Every assertion of the game tests is kept.
 */
class ArchiveV3TestKitUnit {
	/**
	 * R12-2 (was {@code SelfCreated3ArchiveTests.versionsStayApart}): a start tied to version 2 builds version 2 (17 high,
	 * no well) and one not tied builds version 3; version 3's kept numbers (the tunnels, the well's cut, front land and the
	 * world's lowest block) give back the same well; the small annex.
	 */
	@Test
	void versionsStayApart() {
		Mc.boot();
		Start start = new Start(new BlockPos(1000, ArchiveV3TestKit.FLOOR, 2000), Direction.EAST, ArchivePlan.variant3(true, 0.08, false, 0, -64), 9L);
		ArchivePlan old = ArchivePlan.of(start.withVersion(2), new int[0]);
		ArchivePlan now = ArchivePlan.of(start, new int[0]);
		assertTrue(old.version == 2 && old.well == null && old.height() == ArchivePlan.HEIGHT && old.cols == 7, "version 2: " + old.version);
		assertTrue(now.version == ArchiveShape.VERSION && now.well != null && now.height() == ArchivePlan.HEIGHT3, "version 3: " + now.version);
		ArchivePlan kept = ArchivePlan.of(start, now.lengths());
		assertTrue(kept.well != null && kept.well.top == now.well.top && kept.well.land == now.well.land && kept.well.lowest == -64
				&& kept.box().equals(now.box()), "the kept numbers give another well");
		ArchivePlan small = ArchivePlan.of(new Start(start.origin(), start.facing(), ArchivePlan.variant3(true, 0.08, true, 0, -64), 9L), new int[0]);
		assertTrue(small.length == ArchivePlan.LONG && small.cols == 5 && small.rows == 3, "the small annex: " + small.cols + " x " + small.rows);
	}

	/**
	 * Was {@code SelfCreated3ArchiveTests.sitingOfTheStacks}: version 3's siting: the floor 51 under the land (its
	 * ceiling's top 8 under); refused when the land over any part dips (a valley across the hall: the floor would go under
	 * -24); refused when the well's column is in the deep dark at its pool; in a world from 0 to 255 the well's pool keeps
	 * the kit's bottom.
	 */
	@Test
	void sitingOfTheStacks() {
		ArchiveSiting siting = new ArchiveSiting();
		ChunkPos chunk = new ChunkPos(60, 0);
		Optional<Start> flat = siting.find(ArchiveTestKit.query(Mc.registries(), chunk, 70, Biomes.PLAINS));
		assertTrue(flat.isPresent() && flat.get().origin().getY() <= 70 - ArchiveSiting.UNDER_GROUND3, "flat: " + flat);
		// A valley 40 deep, 12 wide, across the middle of where the hall goes: the floor follows it down or refuses.
		Start s = flat.get();
		ArchivePlan p = ArchivePlan.of(s, new int[0]);
		BlockPos mid = p.at(0, 0, -p.length / 2);
		Holder<Biome> plains = Mc.registries().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.PLAINS);
		Terrain valley = new ArchiveV3TestKit.Dipped(70, 30, mid, 6, plains, null);
		Optional<Start> over = siting.find(withTerrain(chunk, valley));
		assertTrue(over.isEmpty() || over.get().origin().getY() <= 30 - ArchiveSiting.UNDER_GROUND3, "over a valley: " + over);
		Terrain deepDark = new ArchiveV3TestKit.Dipped(70, 70, mid, 0, plains, Mc.registries().lookupOrThrow(Registries.BIOME).getOrThrow(Biomes.DEEP_DARK));
		assertTrue(siting.find(withTerrain(chunk, deepDark)).isEmpty(), "the well in the deep dark");
		Siting.Query low = new Siting.Query(chunk, new ArchiveTestKit.Flat(110, plains), ArchiveTestKit.query(Mc.registries(), chunk, 110, Biomes.PLAINS).snapshot(),
				42L, RandomSource.create(1), 0, 255);
		Optional<Start> shallow = siting.find(low);
		if (shallow.isPresent()) {
			ArchivePlan sp = ArchivePlan.of(shallow.get(), new ArchiveTestKit.Flat(110, plains));
			assertTrue(sp.well != null && sp.well.lowest == 0 && sp.box().minY() >= Heights.BOTTOM, "a 0 to 255 world: " + sp.box());
		}
	}

	/** A siting query over the vanilla registries with the given terrain. */
	private static Siting.Query withTerrain(ChunkPos chunk, Terrain terrain) {
		Siting.Query q = ArchiveTestKit.query(Mc.registries(), chunk, 70, Biomes.PLAINS);
		return new Siting.Query(chunk, terrain, q.snapshot(), q.worldSeed(), RandomSource.create(chunk.pack()), q.minY(), q.maxY());
	}
}

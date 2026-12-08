package com.forzacode.a1016_02.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link SelfCreated2HeightsTests} (no world needed). */
class SelfCreated2HeightsTestsUnit {
	/**
	 * A cell a place's fill read or set in a chunk is kept from every other chunk's decoration until its chunk is
	 * finished: a neighbour's write is refused, the chunk's own decoration and the place's own writes pass, other cells
	 * and other dimensions are untouched, and a finished chunk is free again. (The client run with
	 * {@code -Da1016_02.sc2real} generates real places with every feature round them: nothing written into them after.)
	 */
	@Test
	void laterWorldgenCannotWriteIntoAPlacesCells() {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim = net.minecraft.world.level.Level.OVERWORLD;
		BlockPos cell = new BlockPos(-2_600_000 + 5, 70, 2_600_000 + 7);
		ChunkPos home = new ChunkPos(cell.getX() >> 4, cell.getZ() >> 4);
		ChunkPos neighbour = new ChunkPos(home.x() + 1, home.z());
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, cell, -64, 384);
		try {
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell), "a neighbour's decoration wrote into it");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, home, cell), "its own chunk's decoration was refused");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell.above()), "a cell nobody guards");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(net.minecraft.world.level.Level.NETHER, neighbour, cell), "another dimension");
			boolean[] own = {true};
			com.forzacode.a1016_02.world.sc2.kit.Guard.asOwn(() -> own[0] = com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell));
			assertFalse(own[0], "the place's own write was refused");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.guarded(dim, home) == 1, "one cell guarded");
		} finally {
			com.forzacode.a1016_02.world.sc2.kit.Guard.finished(dim, home);
		}
		assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, cell), "a finished chunk is still guarded");
	}
	/**
	 * R12-13: a chunk's guard holds bits only for the 16-high sections a place touched, so a data pack's 4 064-high level
	 * costs no more than the default one: a cell at the very bottom and one at the very top are two sections, both kept,
	 * the cells between them unguarded.
	 */
	@Test
	void aGuardHoldsOnlyTheSectionsAPlaceTouched() {
		net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dim = net.minecraft.world.level.Level.OVERWORLD;
		BlockPos low = new BlockPos(-2_600_112 + 3, -2032, 2_600_096 + 13);
		BlockPos high = new BlockPos(low.getX() + 9, 2031, low.getZ() - 6);
		ChunkPos home = new ChunkPos(low.getX() >> 4, low.getZ() >> 4);
		ChunkPos neighbour = new ChunkPos(home.x(), home.z() + 1);
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, low, -2032, 4064);
		com.forzacode.a1016_02.world.sc2.kit.Guard.guard(dim, high, -2032, 4064);
		try {
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home) == 2, "sections held: "
					+ com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home));
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.guarded(dim, home) == 2, "two cells guarded");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, low), "the bottom cell");
			assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, high), "the top cell");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, low.above()), "a cell of the bottom section");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, new BlockPos(low.getX(), 0, low.getZ())),
					"a cell between them");
			assertFalse(com.forzacode.a1016_02.world.sc2.kit.Guard.refuses(dim, neighbour, high.above()), "over the level's top");
		} finally {
			com.forzacode.a1016_02.world.sc2.kit.Guard.finished(dim, home);
		}
		assertTrue(com.forzacode.a1016_02.world.sc2.kit.Guard.sections(dim, home) == 0, "a finished chunk keeps its sections");
	}}

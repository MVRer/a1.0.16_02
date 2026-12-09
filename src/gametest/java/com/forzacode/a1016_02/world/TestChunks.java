package com.forzacode.a1016_02.world;

import java.util.ArrayList;
import java.util.List;

import com.forzacode.a1016_02.world.live.NewScarPlacer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Loading the test's own land: every chunk ticketed first, then each waited for (made side by side, not one by one). */
final class TestChunks {
	private TestChunks() {
	}

	/** A box's chunks and one round them. */
	static List<ChunkPos> around(BoundingBox box) {
		List<ChunkPos> out = new ArrayList<>();
		for (int cx = (box.minX() >> 4) - 1; cx <= (box.maxX() >> 4) + 1; cx++) {
			for (int cz = (box.minZ() >> 4) - 1; cz <= (box.maxZ() >> 4) + 1; cz++) {
				out.add(new ChunkPos(cx, cz));
			}
		}
		return out;
	}

	/** Loads a box's chunks and one round them, each kept by a ticket. */
	static void load(ServerLevel level, BoundingBox box) {
		load(level, around(box));
	}

	/**
	 * Loads these chunks, each kept by a ticket: all ticketed before the first is waited for, so the chunk system makes
	 * them together. The same tickets and the same chunks loaded when it returns as ticketing and waiting one at a time.
	 */
	static void load(ServerLevel level, List<ChunkPos> chunks) {
		for (ChunkPos chunk : chunks) {
			level.getChunkSource().addTicketWithRadius(NewScarPlacer.TICKET, chunk, 0);
		}
		for (ChunkPos chunk : chunks) {
			level.getChunk(chunk.x(), chunk.z());
		}
		settle(level);
	}

	/**
	 * Runs the chunk system's queued main-thread work until none is left (at most 10 s). A chunk is returned once it is
	 * generated, but the step that makes its entity section visible to the level's entity lookups is queued after that; a
	 * test that adds an entity and looks it up straight away could otherwise miss it on a busy machine (a CI flake in
	 * SelfCreated2PyramidTests). Waits for nothing the chunks don't already have queued, so it can't hang.
	 */
	static void settle(ServerLevel level) {
		long until = System.nanoTime() + 10_000_000_000L;
		while (level.getChunkSource().pollTask() && System.nanoTime() < until) {
			// keep draining
		}
	}
}

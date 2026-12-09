package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreated3KitTests.*;

import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.forzacode.a1016_02.world.sc2.s16.Sc16Config;
import com.forzacode.a1016_02.world.sc2.s17.Sc17Config;
import com.forzacode.a1016_02.world.sc2.s18.Sc18Config;
import com.forzacode.a1016_02.world.sc2.s19.LineMarker;
import com.forzacode.a1016_02.world.sc2.s20.Sc20Config;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated3KitTests} (no world needed). */
class SelfCreated3KitTestsUnit {
	/** The registries for every test here (the marker's placement class needs them too, run alone or first). */
	@org.junit.jupiter.api.BeforeAll
	static void boot() {
		Mc.boot();
	}

	/**
	 * Every kind is decided in Alone (no stage gate by default), never before the world spawn is known, never within its
	 * R0 of the origin or the world spawn; a stage raised by hand is still honoured; the configs' new numbers.
	 */
	@Test
	void theGatesDecideInAloneButNeverBeforeTheSpawnNorWithinR0() {
		Mc.mod();
		Sc16Config c16 = new Sc16Config();
		Sc17Config c17 = new Sc17Config();
		Sc18Config c18 = new Sc18Config();
		Sc20Config c20 = new Sc20Config();
		assertTrue(c16.fromStage == 0 && c17.fromStage == 0 && c18.fromStage == 0 && c20.fromStage == 0, "a stage gate by default");
		// Round 4 (D-128): R0 is each kind's smallest class's distance (16 and 20 from the small one's 600, 17 and 18 the medium's 1000).
		assertTrue(c16.minOriginDistance == 600 && c17.minOriginDistance == 1000 && c18.minOriginDistance == 1000 && c20.minOriginDistance == 600,
				"R0: " + c16.minOriginDistance + " " + c17.minOriginDistance + " " + c18.minOriginDistance + " " + c20.minOriginDistance);
		Map<String, Object> configs = Map.of("s16", c16, "s17", c17, "s18", c18, "s20", c20);
		Snapshot alone = new Snapshot(true, Stage.ALONE, BlockPos.ZERO, 1L, 2L, configs, true);
		Snapshot unknown = new Snapshot(true, Stage.TRACES, BlockPos.ZERO, 1L, 2L, configs, false);
		Snapshot spawnFar = new Snapshot(true, Stage.ALONE, new BlockPos(5000, 70, 0), 1L, 2L, configs, true);
		for (String id : List.of("s16", "s17", "s18", "s20")) {
			Sc2Kind kind = Sc2Kind.get(id);
			int r0 = ((Sc2Kind.Gates) configs.get(id)).minOriginDistance();
			ChunkPos out = ChunkPos.containing(new BlockPos(r0 + 40, 0, 0));
			ChunkPos in = ChunkPos.containing(new BlockPos(r0 - 40, 0, 0));
			assertTrue(Snapshot.refusal(alone, kind, out) == null, id + " refused in Alone: " + Snapshot.refusal(alone, kind, out));
			assertTrue(Snapshot.refusal(alone, kind, in) != null, id + " within R0 of the origin");
			assertTrue(Snapshot.refusal(unknown, kind, out) != null, id + " before the world spawn is known");
			ChunkPos nearSpawn = ChunkPos.containing(new BlockPos(5000 + r0 - 40, 0, 0));
			assertTrue(Snapshot.refusal(spawnFar, kind, nearSpawn) != null, id + " within R0 of the world spawn");
		}
		c18.fromStage = 2;
		assertTrue(String.valueOf(Snapshot.refusal(alone, Sc2Kind.get("s18"), ChunkPos.containing(new BlockPos(900, 0, 0)))).contains("stage"),
				"a raised stage is not honoured");
	}

	/**
	 * R3-V: the marker's placement is asked by every chunk worldgen makes, and asking it for the marks lays the line out
	 * (every place along the four half-axes sited): a new world's spawn chunks paid that while its loading screen waited.
	 * Only a chunk on an axis and 32 or more chunks out may hold a mark, and every segment's chunks (its ends and its middle, as
	 * {@code LineMarker}) of many worlds' planned lines is such a chunk; the chunks round the origin and off the axes are not.
	 */
	@Test
	void theLinesMarkerIsAskedOnlyOnTheAxesPastTheirNearEnds() {
		List<String> wrong = new ArrayList<>();
		com.forzacode.a1016_02.world.sc2.s19.Sc19Config config = new com.forzacode.a1016_02.world.sc2.s19.Sc19Config();
		java.util.Random seeds = new java.util.Random(0x19A5L);
		for (int w = 0; w < 64; w++) {
			for (com.forzacode.a1016_02.world.sc2.s19.LinePlan.Segment s : com.forzacode.a1016_02.world.sc2.s19.LinePlan.of(seeds.nextLong(), seeds.nextLong(),
					config, -64, 320)) {
				for (int t : new int[] {s.t0(), (s.t0() + s.t1()) / 2, s.t1()}) {
					ChunkPos mark = ChunkPos.containing(new BlockPos(s.x(t), 0, s.z(t)));
					if (!com.forzacode.a1016_02.world.sc2.kit.AxesPlacement.onAnAxis(mark.x(), mark.z())) {
						wrong.add("a segment's chunk " + mark + " is not asked");
					}
				}
			}
		}
		for (int x = -31; x <= 31; x++) {
			for (int z = -31; z <= 31; z++) {
				if (com.forzacode.a1016_02.world.sc2.kit.AxesPlacement.onAnAxis(x, z)) {
					wrong.add("asked within 32 of the origin: " + x + ", " + z);
				}
			}
		}
		if (com.forzacode.a1016_02.world.sc2.kit.AxesPlacement.onAnAxis(40, 3) || com.forzacode.a1016_02.world.sc2.kit.AxesPlacement.onAnAxis(-3, -60)) {
			wrong.add("asked off the axes");
		}
		assertTrue(wrong.isEmpty(), wrong.size() + ": " + wrong.stream().limit(8).toList());
	}
}

package com.forzacode.a1016_02.world;

import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc2.WorldSc2;
import com.forzacode.a1016_02.world.sc2.kit.DemoKind;
import com.forzacode.a1016_02.world.sc2.kit.Live;
import com.forzacode.a1016_02.world.sc2.kit.RaysPlacement;
import com.forzacode.a1016_02.world.sc2.kit.Sc2Kind;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static com.forzacode.a1016_02.world.SelfCreated2KitTests.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link SelfCreated2KitTests} (no world needed). */
class SelfCreated2KitTestsUnit {
	/** The rays' placement reads the registries: booted first, whatever order the classes run in. */
	@BeforeAll
	static void boot() {
		Mc.boot();
	}

	/** The same seed gives the same slot chunks; another seed others. */
	@Test
	void raysGiveTheSameChunksForTheSameSeed() {
		RaysPlacement rays = rays();
		List<RaysPlacement.Slot> a = rays.slots(12345L, 10);
		List<RaysPlacement.Slot> again = rays().slots(12345L, 10);
		List<RaysPlacement.Slot> other = rays.slots(54321L, 10);
		assertTrue(a.size() == 30 && a.equals(again), "the same seed gave other slots: " + a + " / " + again);
		assertFalse(a.equals(other), "another seed gave the same slots");
		for (RaysPlacement.Slot slot : a) {
			assertTrue(rays.isSlotChunk(12345L, slot.chunk().x(), slot.chunk().z()), "slot " + slot + " is not a placement chunk");
		}
	}
	/** Three rays, their neighbouring bearings 120 degrees apart within the jitter (8 here: never more than 10 off). */
	@Test
	void raysHaveThreeBearingsEvenlyApartWithinTheJitter() {
		RaysPlacement rays = rays();
		Random random = new Random(3);
		for (int n = 0; n < 200; n++) {
			long seed = random.nextLong();
			double[] b = {rays.bearing(seed, 0), rays.bearing(seed, 1), rays.bearing(seed, 2)};
			for (int i = 0; i < 3; i++) {
				double gap = ((b[(i + 1) % 3] - b[i]) % 360.0 + 360.0) % 360.0;
				assertTrue(Math.abs(gap - 120.0) <= 10.0, "seed " + seed + ": rays " + i + " and " + ((i + 1) % 3) + " are " + gap + " apart");
			}
		}
	}
	/** Slot k sits first + step k along its ray, within the jitter along and across; only slot chunks are placement chunks. */
	@Test
	void raySlotsSitAtTheirDistancesWithinTheJitter() {
		RaysPlacement rays = rays();
		long seed = 99L;
		Set<ChunkPos> slots = new HashSet<>();
		for (RaysPlacement.Slot slot : rays.slots(seed, 6)) {
			double rad = Math.toRadians(rays.bearing(seed, slot.ray()));
			double along = slot.pos().getX() * Math.cos(rad) + slot.pos().getZ() * Math.sin(rad);
			double across = -slot.pos().getX() * Math.sin(rad) + slot.pos().getZ() * Math.cos(rad);
			double expected = 768 + 896.0 * slot.k();
			assertTrue(Math.abs(along - expected) <= 48 + 2, "slot " + slot + " is " + along + " along, not " + expected + " +- 48");
			assertTrue(Math.abs(across) <= 48 + 2, "slot " + slot + " is " + across + " across");
			slots.add(slot.chunk());
		}
		// Around the first slots of each ray, nothing else is a placement chunk.
		for (RaysPlacement.Slot slot : rays.slots(seed, 2)) {
			for (int dx = -6; dx <= 6; dx++) {
				for (int dz = -6; dz <= 6; dz++) {
					ChunkPos chunk = new ChunkPos(slot.chunk().x() + dx, slot.chunk().z() + dz);
					assertTrue(rays.isSlotChunk(seed, chunk.x(), chunk.z()) == slots.contains(chunk), "chunk " + chunk + " is wrong");
				}
			}
		}
		assertFalse(rays.isSlotChunk(seed, 0, 0), "the origin is a slot");
	}
	/**
	 * {@code Live} is called only from the game tests, the gallery and its dev command (never game code, D-093), and from
	 * the one game caller round 4 allows (D-125): the arrivals' builder, {@code world/sc2/arrive/ArrivalBuild.java} (R4-1),
	 * which must call it (worldgen's own path, chunk by chunk).
	 */
	@Test
	void liveIsCalledOnlyFromTestsAndTheGallery() throws IOException {
		Path sources = sourceRoot();
		assertTrue(sources != null, "the mod's sources (src/main/java) were not found from " + Paths.get("").toAbsolutePath());
		Pattern call = Pattern.compile("\\bLive\\s*\\.\\s*(place|placeStart|placeInChunk|finishChunk|startOf|generate|terrain)\\s*\\(");
		String builder = "world/sc2/arrive/ArrivalBuild.java";
		List<String> callers = new ArrayList<>();
		boolean builderCalls = false;
		try (Stream<Path> files = Files.walk(sources)) {
			for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
				String rel = sources.relativize(file).toString().replace('\\', '/');
				String name = file.getFileName().toString();
				if (rel.endsWith("world/sc2/kit/Live.java") || rel.contains("/debug/gallery/") || rel.contains("/debug/client/gallery/")
						|| name.contains("Exhibit") || name.contains("Gallery")) {
					continue;
				}
				Matcher m = call.matcher(Files.readString(file));
				if (!m.find()) {
					continue;
				}
				if (rel.endsWith(builder)) {
					builderCalls = true;
				} else {
					callers.add(rel);
				}
			}
		}
		assertTrue(callers.isEmpty(), "game code calls Live: " + callers);
		assertTrue(builderCalls, "the arrivals' builder (" + builder + ") no longer builds through Live: the exception is stale");
	}
	/** The demo kind is registered only in a development environment (this test run is one). */
	@Test
	void theDemoKindIsRegisteredOnlyInDevelopment() {
		Mc.mod();
		assertTrue(WorldSc2.demoKinds(false).isEmpty(), "outside development a demo kind would be registered");
		assertTrue(WorldSc2.demoKinds(true).contains(DemoKind.KIND), "in development the demo is not listed");
		assertTrue(FabricLoader.getInstance().isDevelopmentEnvironment() == (Sc2Kind.get(DemoKind.ID) != null), "the demo's registration");
	}}

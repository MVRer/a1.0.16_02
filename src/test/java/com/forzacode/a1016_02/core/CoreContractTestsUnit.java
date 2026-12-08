package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.atmosphere.AtmosphereConfig;
import com.forzacode.a1016_02.atmosphere.Curves;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link CoreContractTests} (no world needed). */
class CoreContractTestsUnit {
	@Test
	void fogLimitsMatchAtmosphereClientCurve() {
		AtmosphereConfig cfg = new AtmosphereConfig();
		assertTrue(cfg.fogShape().equals(FogLimits.Shape.DEFAULT), "FogLimits' default shape is not atmosphere's default");
		FogLimits.Shape shape = cfg.fogShape();
		for (int client : new int[] {0, 2, 6, 12, 32}) {
			for (int server : new int[] {2, 10, 32}) {
				int chunks = client > 0 ? Math.min(client, server) : server;
				double base = Math.max(chunks, 2) * 16.0;
				for (float dusk : new float[] {0.0F, 0.15F, 0.45F, 0.7F, 1.0F}) {
					for (long time = 0; time < 24000; time += 250) {
						FogLimits.Result result = FogLimits.of(client, server, dusk, time, shape);
						// What atmosphere's client fog does in the overworld, where the render limit is the base.
						double clientEnd = Curves.fogEnd(base, cfg.duskMinFogBlocks, dusk * Curves.duskWeight(time, cfg.duskNightWeight));
						assertTrue(result.renderLimit() == base, "render limit " + result.renderLimit() + " for " + client + "/" + server);
						assertTrue(Math.abs(result.fogEnd() - clientEnd) < 1.0E-9,
								"fog end " + result.fogEnd() + " != client " + clientEnd + " at " + client + "/" + server + " dusk " + dusk + " t " + time);
						assertTrue(result.fogEnd() <= result.renderLimit() + 1.0E-9, "fog pushed out past the render limit");
					}
				}
			}
		}
		FogLimits.Result noon = FogLimits.of(12, 12, 1.0F, 6000, shape);
		FogLimits.Result dusk = FogLimits.of(12, 12, 1.0F, 13000, shape);
		assertTrue(noon.fogEnd() == 192.0 && Math.abs(dusk.fogEnd() - cfg.duskMinFogBlocks) < 1.0E-9, "no dusk fog by day, full at dusk");
	}

	@Test
	void worldgenSaltStaysThroughReroll() {
		Mc.boot();
		HerobrineState state = new HerobrineState();
		state.reroll(42L, 5L);
		long salt = state.worldgenSalt();
		assertTrue(salt == HerobrineState.deriveWorldgenSalt(5L) && salt != 5L, "worldgen salt not derived from the profile salt");
		state.reroll(42L, 6L);
		assertTrue(state.worldgenSalt() == salt, "a reroll changed the worldgen salt");

		RegistryOps<Tag> ops = Mc.nbtOps();
		Tag saved = HerobrineState.CODEC.encodeStart(ops, state).getOrThrow();
		HerobrineState loaded = HerobrineState.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(loaded.worldgenSalt() == salt && loaded.salt() == 6L, "salts did not round-trip");

		// A world saved before the worldgen salt existed derives it from its profile salt once, then keeps it.
		HerobrineState old = new HerobrineState();
		old.reroll(42L, 9L);
		Tag oldSave = HerobrineState.CODEC.encodeStart(ops, old).getOrThrow();
		((CompoundTag) oldSave).remove("worldgenSalt");
		assertTrue(HerobrineState.CODEC.parse(ops, oldSave).getOrThrow().worldgenSalt() == HerobrineState.deriveWorldgenSalt(9L),
				"an old save did not derive its worldgen salt");
	}

	@Test
	void protectedAreasAnswerAndRoundTrip() {
		Mc.boot();
		ProtectedAreas areas = new ProtectedAreas();
		BoundingBox grove = new BoundingBox(0, 60, 0, 10, 90, 10);
		areas.protect("test:grove", Level.OVERWORLD, grove);
		assertTrue(areas.isProtected(Level.OVERWORLD, new BlockPos(5, 70, 5)), "inside not protected");
		assertFalse(areas.isProtected(Level.OVERWORLD, new BlockPos(11, 70, 5)), "outside protected");
		assertFalse(areas.isProtected(Level.NETHER, new BlockPos(5, 70, 5)), "protected in another dimension");
		assertTrue(!areas.intersects(Level.OVERWORLD, new BoundingBox(10, 0, 10, 20, 0, 20))
				&& areas.intersects(Level.OVERWORLD, new BoundingBox(10, 0, 10, 20, 100, 20)), "intersects");
		areas.protect("test:grove", Level.OVERWORLD, new BoundingBox(100, 60, 100, 110, 90, 110));
		assertTrue(areas.all().size() == 1 && !areas.isProtected(Level.OVERWORLD, new BlockPos(5, 70, 5)), "protecting the same id again did not move it");

		RegistryOps<Tag> ops = Mc.nbtOps();
		ProtectedAreas.Data data = new ProtectedAreas.Data();
		data.areas.put("test:grove", new ProtectedAreas.Area("test:grove", Level.OVERWORLD, grove));
		ProtectedAreas.Data loaded = ProtectedAreas.Data.CODEC.parse(ops, ProtectedAreas.Data.CODEC.encodeStart(ops, data).getOrThrow()).getOrThrow();
		assertTrue(loaded.areas.equals(data.areas), "protected areas did not round-trip");
		assertTrue(areas.unprotect("test:grove") && areas.all().isEmpty() && !areas.unprotect("test:grove"), "unprotect");
	}
}

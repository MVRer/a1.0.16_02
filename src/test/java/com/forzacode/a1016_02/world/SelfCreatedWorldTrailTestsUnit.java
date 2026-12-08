package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreatedWorldTrailTests.*;

import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.world.sc.TorchTrail;
import com.forzacode.a1016_02.world.sc.Tracks;
import com.forzacode.a1016_02.world.sc.Turned;
import com.forzacode.a1016_02.world.sc.WhereHeStood;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedWorldTrailTests} (no world needed). */
class SelfCreatedWorldTrailTestsUnit {
	/** Each section is version 2 (its keys opaque, D-080) with the design's numbers; an old key's hand edit is kept. */
	@Test
	void theSectionsAreVersionTwoWithTheDesignsNumbers() {
		JsonObject none = new JsonObject();
		Turned.Config turned = ModConfig.readSection(none, Turned.SECTION, Turned.Config.class, Turned.Config::new);
		assertTrue(turned.version == 2 && turned.baseRadius == 12 && turned.nobodyWithin == 16 && turned.awayDistance == 32 && turned.perFireTraces == 1
				&& turned.perFireLater == 2 && turned.minDaysApart == 2 && turned.maxPerBase == 8 && turned.signs, "sc08");
		Tracks.Config tracks = ModConfig.readSection(none, Tracks.SECTION, Tracks.Config.class, Tracks.Config::new);
		assertTrue(tracks.version == 2 && tracks.lengthMin == 14 && tracks.lengthMax == 28 && tracks.stride == 2 && tracks.minPrints == 5
				&& tracks.circleChance == 0.4 && tracks.nobodyWithin == 16 && tracks.awayDistance == 32 && tracks.minDaysApart == 2 && tracks.maxPerBase == 4, "sc09");
		WhereHeStood.Config stood = ModConfig.readSection(none, WhereHeStood.SECTION, WhereHeStood.Config.class, WhereHeStood.Config::new);
		assertTrue(stood.version == 2 && stood.standChance == 0.7 && stood.runChance == 0.35 && stood.clearRadius == 2 && stood.maxRunPrints == 12
				&& stood.retryMinutes == 10 && stood.fogChance == 0.6 && stood.fogRadius == 40 && stood.fogLevel == 0.45F && stood.fogRampTicks == 1200
				&& stood.fogDaysMin == 1 && stood.fogDaysMax == 3 && stood.maxFogPlaces == 4, "sc10");
		TorchTrail.Config trail = ModConfig.readSection(none, TorchTrail.SECTION, TorchTrail.Config.class, TorchTrail.Config::new);
		assertTrue(trail.version == 2 && trail.pathMin == 30 && trail.pathMax == 90 && trail.spacingMin == 8 && trail.spacingMax == 12
				&& trail.shaftMin == 8 && trail.shaftMax == 30 && trail.minDepthBelowSurface == 12 && trail.nobodyWithin == 32 && trail.baseClearance == 64
				&& trail.maxPerWorld == 1, "sc11");
		JsonObject old = JsonParser.parseString("{\"sc11\": {\"pathMin\": 40}}").getAsJsonObject();
		TorchTrail.Config kept = ModConfig.readSection(old, TorchTrail.SECTION, TorchTrail.Config.class, TorchTrail.Config::new);
		assertTrue(kept.version == 2 && kept.pathMin == 40, "a hand edit under the old key was not kept");
	}
}

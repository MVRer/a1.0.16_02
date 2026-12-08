package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.WorldMultiplayerTests.*;

import com.forzacode.a1016_02.world.live.NewScarPlacer;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link WorldMultiplayerTests} (no world needed). */
class WorldMultiplayerTestsUnit {
	/** World-wide new-scar rate: one real new scar per {@code newScarWorldGapDays} in the whole world, whoever's pacing asks. */
	@Test
	void newScarsKeepAWorldWideRate() {
		WorldConfig config = new WorldConfig();
		WorldData data = new WorldData();
		assertTrue(NewScarPlacer.rateRefusal(data, 9, config) == null, "a world with no new scar refuses one");
		data.setLastNewScarDay(9);
		assertTrue(NewScarPlacer.rateRefusal(data, 9, config) != null, "a second new scar on the same day (another player's card)");
		assertTrue(NewScarPlacer.rateRefusal(data, 9 + config.newScarWorldGapDays, config) == null, "no new scar after the gap");
	}
}

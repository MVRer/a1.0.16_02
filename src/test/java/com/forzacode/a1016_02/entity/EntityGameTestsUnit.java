package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link EntityGameTests} (no world needed). */
class EntityGameTestsUnit {
	@Test
	void eyeStyleDefaultsAndParsing() {
		EntityConfig fresh = new EntityConfig();
		assertTrue(fresh.eyeStyle() == EyeStyle.BRIGHT, "the default eye style is " + fresh.eyeStyle());
		assertTrue(fresh.eyeFogResistance() == 0.5, "the default fog resistance is " + fresh.eyeFogResistance());
		fresh.eyeStyle = null; // an unknown value in the file reads as null
		fresh.eyeFogResistance = 3.0;
		assertTrue(fresh.eyeStyle() == EyeStyle.BRIGHT && fresh.eyeFogResistance() == 1.0, "bad values are not tamed");
		for (EyeStyle style : EyeStyle.values()) {
			assertTrue(EyeStyle.byName(style.shortName()).orElse(null) == style, "does not round-trip: " + style);
		}
		assertTrue(EyeStyle.byName("GLOW").orElse(null) == EyeStyle.GLOW && EyeStyle.byName("red").isEmpty(), "byName");
	}

	@Test
	void olderConfigSectionsGetTheNewDefaults() {
		EntityConfig defaults = new EntityConfig();
		assertTrue(defaults.approachBlocks == 10 && defaults.stareConeDegrees == 8 && defaults.stareBackSeconds == 2 && defaults.stareSeconds == 3
				&& defaults.fleeDistance == 18 && defaults.minSeenSeconds == 3, "playtest defaults");
		assertTrue(defaults.normalFractionMin == 0.55 && defaults.normalFractionMax == 0.75 && defaults.closeFractionMin == 0.35
				&& defaults.closeFractionMax == 0.50 && defaults.closeMinDistance == 16 && defaults.closeMaxDistance == 28 && defaults.minDistance == 12
				&& defaults.fleeSpawnFraction == 0.6, "D-035 defaults");
		assertTrue(defaults.baseRunSpeed == 5.8 && defaults.outrunFactor == 1.1 && defaults.maxRunSpeed == 9.0, "D-036 defaults");
		// A section written before the playtest (no version): the old scaffold values give way, other values stay.
		EntityConfig old = new EntityConfig();
		old.approachBlocks = 6;
		old.stareConeDegrees = 6;
		old.stareBackSeconds = 1.0;
		old.closeMinDistance = 24;
		old.closeMaxDistance = 36;
		old.baseRadius = 80;
		assertTrue(old.upgrade(), "an old section was not upgraded");
		assertTrue(old.approachBlocks == 10 && old.stareConeDegrees == 8 && old.stareBackSeconds == 2 && old.baseRadius == 80,
				"upgrade: approach " + old.approachBlocks + " cone " + old.stareConeDegrees + " back " + old.stareBackSeconds + " base " + old.baseRadius);
		assertTrue(old.closeMinDistance == 16 && old.closeMaxDistance == 28, "the old 24..36 close band stayed: " + old.closeMinDistance);
		// A version 2 section (after the first playtest) keeps its tunings but loses the 24-block close band.
		EntityConfig v2 = new EntityConfig();
		v2.version = 2;
		v2.approachBlocks = 7;
		v2.closeMinDistance = 24;
		v2.closeMaxDistance = 36;
		assertTrue(v2.upgrade() && v2.approachBlocks == 7 && v2.closeMinDistance == 16 && v2.closeMaxDistance == 28, "version 2 upgrade");
		// Once upgraded, values tuned later are left alone.
		old.approachBlocks = 14;
		old.closeMinDistance = 20;
		assertFalse(old.upgrade(), "upgraded twice");
		assertTrue(old.approachBlocks == 14 && old.closeMinDistance == 20, "a later tuning was reset");
	}
}

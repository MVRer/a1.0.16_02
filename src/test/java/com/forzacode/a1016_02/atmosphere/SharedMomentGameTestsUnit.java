package com.forzacode.a1016_02.atmosphere;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SharedMomentGameTests} (no world needed). */
class SharedMomentGameTestsUnit {
	/** Music goes off on the first night any participant is online, once per world. */
	@Test
	void musicGoesOffOnTheWorldsFirstNight() {
		assertTrue(Gates.musicOffNow(false, true, true), "not off on the first night with a participant online");
		assertFalse(Gates.musicOffNow(false, false, true), "off with nobody taking part");
		assertFalse(Gates.musicOffNow(false, true, false), "off by day");
		assertFalse(Gates.musicOffNow(true, true, true), "off twice in one world");
	}
}

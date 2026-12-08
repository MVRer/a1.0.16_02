package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.core.HerobrineState;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link LoreTextTests} (no world needed). */
class LoreTextTestsUnit {
	@Test
	void readIsRecordedOnce() {
		HerobrineState state = new HerobrineState();
		assertTrue(FragmentServiceImpl.recordRead(state, "F06"), "first read");
		assertTrue(state.listRead() && state.fragmentsRead().contains("F06"), "list read flag");
		assertFalse(FragmentServiceImpl.recordRead(state, "F06"), "second read counted again");
		assertTrue(FragmentServiceImpl.recordRead(state, "F01") && !state.fragmentsRead().contains("F02"), "other reads");
	}
}

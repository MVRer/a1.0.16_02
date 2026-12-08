package com.forzacode.a1016_02.debug;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedDebugTests} (no world needed). */
class SelfCreatedDebugTestsUnit {
	/** R3-P: the whole-word rule of round 3's words: their own words trip it, the words they hide in do not. */
	@Test
	void roundThreesWordsAreHeldAsWholeWords() {
		for (String trips : List.of("a fault here", "faults", "the crumbs", "it is hanging", "asleep: 2", "lit", "(well)")) {
			assertTrue(SelfCreatedDebugTests.NAMES_SC3.stream().anyMatch(word -> SelfCreatedDebugTests.wordIn(trips, word)), "not held: " + trips);
		}
		for (String passes : List.of("default", "by default", "changing", "today", "split", "delight", "sweller", "campaign")) {
			assertFalse(SelfCreatedDebugTests.NAMES_SC3.stream().anyMatch(word -> SelfCreatedDebugTests.wordIn(passes, word)), "held: " + passes);
		}
	}
}

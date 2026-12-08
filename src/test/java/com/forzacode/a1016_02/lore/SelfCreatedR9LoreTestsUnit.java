package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.forzacode.a1016_02.accident.Traps;
import com.forzacode.a1016_02.lore.sc.RecordRules;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from SelfCreatedR9LoreTests (removed; its checks moved here) (no world needed). */
class SelfCreatedR9LoreTestsUnit {
	/**
	 * The missing rung, the short bridge, the bare wool and the dark corner each take a block a player placed, ledgered
	 * under {@code accident:<trap>}: (d) counts it in "Times Mined" for the nearest base's player, a second clue beside the
	 * trap's one, and it shows the moment the trap is armed, before anything happened (the dark corner's torches come back
	 * by morning; the count stays).
	 */
	@Test
	void anArmedAccidentLeavesNoSecondClueInTheStatistics() {
		List<String> causes = List.of("accident:" + Traps.MISSING_RUNG.id(), "accident:" + Traps.SHORT_BRIDGE.id(), "accident:" + Traps.BARE_WOOL.id(),
				"accident:" + Traps.DARK_CORNER.id());
		List<String> counted = causes.stream().filter(RecordRules::causeCounts).toList();
		assertTrue(counted.isEmpty(), "(d) counts an armed trap's taken block in the statistics: " + counted);
	}
}

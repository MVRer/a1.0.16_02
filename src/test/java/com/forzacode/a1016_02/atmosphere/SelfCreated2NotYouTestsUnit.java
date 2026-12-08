package com.forzacode.a1016_02.atmosphere;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.forzacode.a1016_02.atmosphere.sc2.s29.S29Card;
import com.forzacode.a1016_02.atmosphere.sc2.s29.Sc29Config;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2NotYouTests} (no world needed). */
class SelfCreated2NotYouTestsUnit {
	/** The card is the design's row, registered; the numbers are the plan's. */
	@Test
	void theCardAndItsNumbersAreThePlans() {
		Mc.mod();
		EventCard card = CardRegistry.get(S29Card.ID).orElseThrow();
		assertTrue(card.tier() == Tier.AMBIENT && card.earliestStage() == Stage.TRACES && card.tags().equals(Set.of(CardTag.SOUND, CardTag.PERSONAL))
				&& card.habits().equals(Set.of(Habit.WATCHER)) && !card.hasFake(), "sc_29 is not the plan's row");
		Sc29Config c = new Sc29Config();
		assertTrue(c.burstMinutes == 5 && c.distanceMin == 18 && c.distanceMax == 28 && c.bearingOff == 100 && c.friendMin == 40 && c.friendMax == 200,
				"the plan's numbers");
		assertTrue(S29Card.apart(170, -170) == 20 && S29Card.apart(0, 100) == 100 && S29Card.apart(350, 10) == 20, "the angle between bearings");
		assertTrue(S29Card.night(18000) && !S29Card.night(6000) && S29Card.night(13000) && !S29Card.night(23000), "night");
	}
}

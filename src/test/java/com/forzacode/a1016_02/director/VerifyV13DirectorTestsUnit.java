package com.forzacode.a1016_02.director;

import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.A1016_02;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.testing.Mc;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link VerifyV13DirectorTests} (no world needed). */
class VerifyV13DirectorTestsUnit {
	@BeforeAll
	static void mod() {
		Mc.mod();
	}

	@Test
	void verifyNoMenuRunsKeepD070sFirstHour() {
		List<CardInfo> deck = DirectorTestSupport.registryDeck();
		List<String> blind = deck.stream().filter(card -> card.has(CardTag.BLIND)).map(CardInfo::id).toList();
		assertTrue(blind.containsAll(List.of("blind_step", "blind_torch", "blind_door")) && deck.stream().anyMatch(card -> card.id().equals("the_screenshot"))
				&& deck.stream().anyMatch(card -> card.id().equals("echo_mining")) && deck.stream().anyMatch(card -> card.id().equals("echo_door")),
				"the registered deck lacks a v1.3 card: " + deck.stream().map(CardInfo::id).toList());
		DirectorConfig none = new DirectorConfig();
		none.simBlindPerHour = 0;
		for (Tempo tempo : Tempo.values()) {
			List<DirectorSim.Result> runs = DirectorTestSupport.registryRuns(tempo, none, deck, null);
			DirectorTestSupport.FirstHour first = DirectorTestSupport.FirstHour.of(runs);
			DirectorTestSupport.FourB rates = DirectorTestSupport.FourB.of(runs, deck);
			DirectorTestSupport.FourB plain = DirectorTestSupport.FourB.of(DirectorTestSupport.registryRuns(tempo), deck);
			A1016_02.LOGGER.info("[a1016] VERIFY no-menu runs {}: {}; {} against menus {}", tempo, first.summary(), rates.summary(), plain.summary());
			String at = tempo + ", no menus, " + first.summary() + ": ";
			assertTrue(first.by30() * 4 >= first.runs() * 3, at + "the first fire by 30 minutes in fewer than 3 runs of 4");
			assertTrue(first.by45() * 10 >= first.runs() * 9, at + "the first fire by 45 minutes in fewer than 9 runs of 10");
			assertTrue(first.twoOrMore() * 10 >= first.runs() * 7, at + "two or more in the first hour in fewer than 7 runs of 10");
			assertTrue(first.most() <= 5, at + "more than five in a first hour");
			for (DirectorSim.Result run : runs) {
				String seed = at + "seed " + run.params.seed + ": ";
				assertTrue(run.fires().stream().noneMatch(e -> blind.contains(e.cardId())), seed + "a BLIND card fired with no blind moment");
				assertTrue(run.violations.isEmpty(), seed + run.violations);
				List<String> hard = DirectorTestSupport.feltHardLimits(run, deck);
				assertTrue(hard.isEmpty(), seed + hard);
			}
		}
	}
}

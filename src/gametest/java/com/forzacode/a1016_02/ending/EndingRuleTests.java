package com.forzacode.a1016_02.ending;

import com.forzacode.a1016_02.ending.d.EndingDGameTests;

import static com.forzacode.a1016_02.ending.EndingTestSupport.facts;

import java.util.Optional;

import com.forzacode.a1016_02.core.GameClock;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.Stage;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.gametest.framework.GameTestHelper;

/**
 * The commit rules of Endings A, B and C as pure functions of the facts, with a forced clock: each condition on its
 * own, the order between paths, and the director flags the paths use.
 */
public class EndingRuleTests extends EndingDGameTests {
	static final long DAY = GameClock.TICKS_PER_DAY;
	static final long NEVER = EndingState.NEVER;
	static final int OBEY_DAYS = 3;

	static void expectWhy(GameTestHelper helper, Optional<String> why, String contains, String what) {
		helper.assertTrue(why.isPresent(), what + ": it committed");
		helper.assertTrue(why.get().contains(contains), what + ": expected '" + contains + "' in '" + why.get() + "'");
	}

	/** "Stop." at day 20 after naming him at day 19; the last read at day 18, the last trace visit on day 17. */
	static EndingFacts obeying(long now) {
		return facts(Stage.TELLING, true, now, 20 * DAY, 19 * DAY, 19 * DAY, 18 * DAY, 17, NEVER, 4, 0, 30, 0, 0, 0, false, 0, 0, 0);
	}

	/** Everything Ending C needs, on day 14: two fragments burned, none held, 32 of 40 own blocks broken, 8 left. */
	static EndingFacts recordKept(long now) {
		return facts(Stage.TELLING, true, now, 5 * DAY, 10 * DAY, 10 * DAY, NEVER, 10, 10 * DAY, 6, 0, 20, 0, 2, 0, false, 40, 8, 32);
	}
}

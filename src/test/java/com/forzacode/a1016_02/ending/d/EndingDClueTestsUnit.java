package com.forzacode.a1016_02.ending.d;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.ending.EndingApi;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link EndingDClueTests} (no world needed). */
class EndingDClueTestsUnit {
	@Test
	void theChainPublishesItsStepAndDayForTheLateClues() {
		Mc.boot(); // HerobrineState needs the registries for its codec
		HerobrineState state = new HerobrineState();
		EndingDState data = new EndingDState();
		assertFalse(Chain.publish(state, data, 4), "step 1's clock started before F23 was read");
		state.markFragmentRead("F23");
		assertTrue(Chain.publish(state, data, 4) && state.hasFlag(EndingApi.D_STEP_FLAG + 1) && state.hasFlag(EndingApi.D_STEP_DAY_FLAG + 4),
				"step 1's clock did not start on the day F23 was read: " + state.flags());
		assertFalse(Chain.publish(state, data, 9) || state.hasFlag(EndingApi.D_STEP_DAY_FLAG + 9), "the clock restarted on the same step");
		data.setStep(Step.TORCHES);
		assertTrue(Chain.publish(state, data, 9), "the advance was not published");
		long steps = state.flags().stream().filter(f -> f.startsWith(EndingApi.D_STEP_FLAG)).count();
		long days = state.flags().stream().filter(f -> f.startsWith(EndingApi.D_STEP_DAY_FLAG)).count();
		assertTrue(state.hasFlag(EndingApi.D_STEP_FLAG + 5) && state.hasFlag(EndingApi.D_STEP_DAY_FLAG + 9) && steps == 1 && days == 1,
				"the flags after the advance: " + state.flags());
	}
}

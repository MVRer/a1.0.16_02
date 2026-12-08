package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.WorldProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link LorePlacementTests} (no world needed). */
class LorePlacementTestsUnit {
	@Test
	void placeIsIdempotentAndGatedOnTheProfile() {
		HerobrineState state = new HerobrineState();
		state.reroll(42L, 7L);
		String enabled = state.profile().fragments().iterator().next();
		String disabled = WorldProfile.allFragmentIds().stream().filter(id -> !state.profile().fragments().contains(id)).findFirst().orElseThrow();
		int[] calls = new int[1];
		assertFalse(FragmentServiceImpl.placeOnce(state, disabled, () -> ++calls[0] > 0), "a fragment this world did not roll was placed");
		assertTrue(FragmentServiceImpl.placeOnce(state, enabled, () -> ++calls[0] > 0) && calls[0] == 1, "the first place did not place");
		state.setFragmentPlaced(enabled, GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO));
		assertTrue(FragmentServiceImpl.placeOnce(state, enabled, () -> ++calls[0] > 0) && calls[0] == 1, "a second place placed again");
	}
}

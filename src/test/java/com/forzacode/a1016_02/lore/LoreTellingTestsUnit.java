package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link LoreTellingTests} (no world needed). */
class LoreTellingTestsUnit {
	// --- detection ---

	@Test
	void hisNameIsFoundInEveryDisguise() {
		for (String text : List.of("Herobrine", "HEROBRINE", "hero brine", "H.E.R.O.B.R.I.N.E", "her0br1ne", "h3r0br1n3", "Hérobrine",
				"i saw herobrine!", "hero\nbrine", "sorry, h-e-r-o-b-r-i-n-e", "HeRoBrInE?")) {
			assertTrue(NameMatcher.namesHim(text), "missed his name in '" + text + "'");
		}
		for (String text : List.of("hero", "brine", "heroine", "a hero by the brine", "herobrain", "", "the developer")) {
			assertFalse(NameMatcher.namesHim(text), "found his name in '" + text + "'");
		}
	}

	@Test
	void rememberedSignsAreCapped() {
		TellingData data = new TellingData();
		java.util.UUID writer = java.util.UUID.randomUUID();
		GlobalPos stop = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 1, 0));
		data.putSign(new TellingData.WrittenSign(stop, writer, "herobrine", true, true, 0, 0, false, false), 3);
		data.setStopCandidate(stop);
		for (int n = 1; n <= 6; n++) {
			GlobalPos at = GlobalPos.of(Level.OVERWORLD, new BlockPos(n, 1, 0));
			data.putSign(new TellingData.WrittenSign(at, writer, "sign " + n, false, false, n, 0, true, false), 3);
		}
		assertTrue(data.signs().size() == 3, "kept " + data.signs().size());
		assertTrue(data.sign(stop).isPresent(), "the Stop. candidate was forgotten");
		assertTrue(data.signs().stream().mapToLong(TellingData.WrittenSign::seq).min().orElse(0) == 0
				&& data.signs().stream().anyMatch(sign -> sign.seq() == 6), "not the newest kept: " + data.signs());
	}
}

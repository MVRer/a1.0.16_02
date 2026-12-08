package com.forzacode.a1016_02.accident;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import net.minecraft.server.level.ServerLevel;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link AttributionGameTests} (no world needed). */
class AttributionGameTestsUnit {
	@Test
	void spawnHookIsWoven() {
		boolean woven = Arrays.stream(ServerLevel.class.getDeclaredMethods()).anyMatch(m -> m.getName().contains("a1016$onFreshEntity"));
		assertTrue(woven, "the spawn hook mixin is not applied");
	}
}

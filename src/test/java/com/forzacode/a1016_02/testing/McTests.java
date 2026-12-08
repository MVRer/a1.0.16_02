package com.forzacode.a1016_02.testing;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.forzacode.a1016_02.entity.ModEntities;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.Test;

/** The unit layer's own check: Minecraft's registries, the mod's registered content and its initializer load without a server. */
class McTests {
	@Test
	void modLoadsWithoutAServer() {
		Mc.mod();
		assertNotNull(BuiltInRegistries.ENTITY_TYPE.getKey(ModEntities.HIM));
		assertNotNull(Mc.nbtOps());
	}
}

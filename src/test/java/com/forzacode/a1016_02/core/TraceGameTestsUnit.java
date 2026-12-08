package com.forzacode.a1016_02.core;

import com.forzacode.a1016_02.testing.Mc;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link TraceGameTests} (no world needed). */
class TraceGameTestsUnit {
	@Test
	void siteRecordedDuringSaveStaysDirty() {
		Mc.boot();
		SiteRegistry.Data data = new SiteRegistry.Data();
		data.setDirty(); // as the storage does for new data
		data.snapshot(); // the storage encodes...
		data.sites.add(new SiteRegistry.Site(1, SiteType.CROSS, Level.OVERWORLD, BlockPos.ZERO, 2, Optional.empty()));
		data.setDirty(); // ...a worldgen thread records a site...
		data.setDirty(false); // ...then the storage marks the data clean
		assertTrue(data.isDirty(), "a site recorded during a save would be lost");
		data.snapshot();
		data.setDirty(false);
		assertFalse(data.isDirty(), "still dirty after a full save");
	}
}

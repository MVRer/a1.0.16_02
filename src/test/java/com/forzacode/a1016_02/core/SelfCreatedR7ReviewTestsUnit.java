package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedR7ReviewTests} (no world needed). */
class SelfCreatedR7ReviewTestsUnit {
	/**
	 * Rule 1 (ARCHITECTURE, "Self-created layer"): nothing writes outside the world's own folder, and "a folder that
	 * resolves outside it through a link is refused". {@code writeInWorld} creates the target's folders first and checks
	 * after, so a link inside the world folder gets a new folder made outside it before the write is refused.
	 */
	@Test
	void writingInTheWorldNeverMakesAFolderOutsideIt() {
		Path root = null;
		try {
			root = Files.createTempDirectory("a1016-r7");
			Path world = Files.createDirectory(root.resolve("world"));
			Path outside = Files.createDirectory(root.resolve("outside"));
			Files.createSymbolicLink(world.resolve("data"), outside);
			boolean wrote = SelfCreated.writeInWorld(world, "data/a1016_02/sc14.dat", new byte[] { 1, 2, 3 });
			boolean madeOutside = Files.exists(outside.resolve("a1016_02"));
			assertFalse(wrote, "a write through a link out of the world's folder was let through");
			assertFalse(madeOutside, "a folder was made outside the world's folder: " + outside.resolve("a1016_02"));
		} catch (IOException e) {
			assertTrue(false, "setup: " + e);
		} finally {
			SelfCreatedR7ReviewTests.delete(root);
		}
	}
}

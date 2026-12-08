package com.forzacode.a1016_02.debug.gallery;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import com.forzacode.a1016_02.core.Gallery;
import com.forzacode.a1016_02.testing.Mc;

import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2GalleryTests} (no world needed). */
class SelfCreated2GalleryTestsUnit {
	@Test
	void thePngWriterRoundTripsAndScales() {
		Random random = new Random(1016);
		for (int[] size : new int[][] {{1, 1}, {7, 3}, {16, 16}, {33, 9}}) {
			int[] argb = new int[size[0] * size[1]];
			for (int i = 0; i < argb.length; i++) {
				argb[i] = random.nextInt();
			}
			argb[0] = 0;
			Png.Image image = new Png.Image(size[0], size[1], argb);
			byte[] bytes = Png.write(image);
			assertTrue(bytes.length > 8 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G', "not a PNG");
			assertTrue(Png.read(bytes).equals(image), size[0] + " x " + size[1] + " did not come back the same");
		}
		Png.Image two = new Png.Image(2, 1, new int[] {0xFF112233, 0x80445566});
		Png.Image big = Blueprint.scaled(two, 3);
		assertTrue(big.width() == 6 && big.height() == 3 && big.at(2, 2) == 0xFF112233 && big.at(3, 0) == 0x80445566, "scaling");
		assertTrue(Png.read(Png.write(big)).equals(big), "a scaled render did not come back the same");
	}

	@Test
	void registerDoesNothingOutsideADevelopmentEnvironment() {
		Mc.mod();
		Gallery.Exhibit probe = new Gallery.Exhibit("zz_probe", "zz", (level, origin, seed) -> new Gallery.Placed(new BoundingBox(origin), List.of(), List.of()));
		try {
			assertFalse(Gallery.register(probe, false), "registered outside a development environment");
			assertTrue(Gallery.get("zz_probe").isEmpty(), "an exhibit exists outside a development environment");
			assertTrue(Gallery.active(), "the game tests are a development environment");
			assertTrue(Gallery.get("00").isPresent(), "00 is not registered in a development environment");
			assertTrue(Gallery.register(probe, true) && Gallery.get("zz_probe").isPresent(), "not registered in a development environment");
			List<String> unknown = new ArrayList<>();
			assertTrue(Gallery.named("zz_probe, 00,nope", unknown).stream().map(Gallery.Exhibit::id).toList().equals(List.of("zz_probe", "00"))
					&& unknown.equals(List.of("nope")), "the list is not read in order: " + unknown);
		} finally {
			Gallery.unregister("zz_probe");
		}
	}
}

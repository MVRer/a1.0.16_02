package com.forzacode.a1016_02.atmosphere;

/**
 * The dusk fog builds so gradually that the player barely notices it getting foggy until it is (Mariano's playtest:
 * "dusk fog pops up too abrupt"). The client's fog math ({@link Curves#applyDusk}) is sampled every second across whole
 * days and across level changes, starting from vanilla's overworld fog, and no step may move the fog by more than a
 * small share of the render distance. Deep dusk and the night keep the look tuned in v0.4.
 */
public class DuskFogGameTests extends FogWeatherGameTests {
	/**
	 * Vanilla's overworld fog for a render distance in blocks (AtmosphericFogEnvironment and FogRenderer.setupFog):
	 * a faint haze from the camera to 1024 blocks, a short wall at the render limit, sky to the render limit (at most
	 * 512), clouds to 2048 (cloud range 128 chunks). Rain moves the haze's start 160 blocks in and its end 256.
	 */
	static Curves.Fog vanilla(double r, boolean rain) {
		double span = Math.clamp(r / 10.0, 4.0, 64.0);
		return new Curves.Fog().set(rain ? -160.0 : 0.0, rain ? 768.0 : 1024.0, r - span, r, Math.min(r, 512.0), 2048.0);
	}
}

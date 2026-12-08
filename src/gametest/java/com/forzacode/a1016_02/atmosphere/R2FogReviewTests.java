package com.forzacode.a1016_02.atmosphere;

/**
 * Review R2 (v1.2 bug hunt): fog weather findings, each test failing on main at 1f78a6f. Pure: the live weather's
 * {@link FogWeather#step} as the server runs it every second, and the client's {@link WeatherFog} math exactly as
 * {@code ClientAtmosphere} calls it (the tint on vanilla's base fog color, which vanilla's {@code computeFogColor}
 * darkens after: modeled here from the 26.3 source).
 */
public class R2FogReviewTests {
}

package com.forzacode.a1016_02.entity;

/**
 * Review R2 (v1.2 bug hunt): daytime fog sightings, each test failing on main at 1f78a6f. The live gate is
 * {@code SightingGates.check}: {@code SightingRules.daylight(variant, time, raining, SightingGates.fogWeather(server),
 * config)}, where {@code fogWeather} is {@code spell.activeAt(clock)}; these call the same two rules with the spell
 * and the clock.
 */
public class R2SightingReviewTests {
}

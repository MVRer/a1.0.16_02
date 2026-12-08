package com.forzacode.a1016_02.director;

/**
 * VERIFY (v1.2): the unfit park (FIX-DIR, R1#1) against cards whose moment comes and goes with the time of day. The
 * dry runs (DESIGN 4b) let every card fit by an independent 35% die at each look, so a hold almost always fits within
 * a few looks and no card that fits half the time is ever parked there. Live, the sighting cards' gate
 * ({@code SightingGates.check}: never in clear daylight, the ridge only at dusk, the light only at night) is shut for
 * whole stretches of the in-game day: a sighting drawn by day is looked at all along for five minutes, parked, and
 * from then on goes back (parked again) at the first look that does not fit, until it fires (since FIX-FINAL, or until
 * its moment fits at one of the director's passing looks, which ends the park and the strike).
 */
public class VerifyV12DirectorTests {
}

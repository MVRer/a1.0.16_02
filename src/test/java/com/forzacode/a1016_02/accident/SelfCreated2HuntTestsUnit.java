package com.forzacode.a1016_02.accident;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.forzacode.a1016_02.accident.sc2.HuntData;
import com.forzacode.a1016_02.accident.sc2.Hunts;
import com.forzacode.a1016_02.accident.sc2.s25.Pack;
import com.forzacode.a1016_02.accident.sc2.s25.PackTrap;
import com.forzacode.a1016_02.accident.sc2.s25.Sc25Config;
import com.forzacode.a1016_02.accident.sc2.s26.Call;
import com.forzacode.a1016_02.accident.sc2.s26.CallTrap;
import com.forzacode.a1016_02.accident.sc2.s26.Sc26Config;
import com.forzacode.a1016_02.testing.Mc;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2HuntTests} (no world needed). */
class SelfCreated2HuntTestsUnit {
	/** Twice as likely tonight for a player who was inside one of his places within 2 in-game days: the chance, and over 400 players. */
	@Test
	void beingInsideOneOfHisPlacesDoublesTonightsChance() {
		Sc25Config cfg = new Sc25Config();
		// Version 1's day roll (FIX-SC2-PACE made 1.0 the default: the director's own clock paces the hunts); the factor
		// still doubles a lower one set by hand.
		cfg.nightChance = 0.5;
		long[] trespass = {-1};
		long now = 500_000;
		PackTrap.Env env = new PackTrap.Env(cfg, new HuntData(), l -> List.of(), () -> true, () -> 7, () -> now, () -> true, () -> null, uuid -> trespass[0], 42L,
				false);
		UUID one = UUID.randomUUID();
		assertTrue(Math.abs(PackTrap.chance(env, one) - 0.5) < 1.0E-9, "no trespass: " + PackTrap.chance(env, one));
		trespass[0] = now - 30_000;
		assertTrue(Math.abs(PackTrap.chance(env, one) - 1.0) < 1.0E-9, "a trespass a day ago: " + PackTrap.chance(env, one));
		trespass[0] = now - 60_000;
		assertTrue(Math.abs(PackTrap.chance(env, one) - 0.5) < 1.0E-9, "two and a half days ago: " + PackTrap.chance(env, one));
		int plain = 0;
		int inside = 0;
		for (int i = 0; i < 400; i++) {
			UUID player = new UUID(i * 7919L, i * 104729L);
			trespass[0] = -1;
			plain += PackTrap.tonight(env, player) ? 1 : 0;
			trespass[0] = now - 1000;
			inside += PackTrap.tonight(env, player) ? 1 : 0;
		}
		assertTrue(plain > 150 && plain < 250 && inside == 400, "nights that fit: " + plain + " plain, " + inside + " after a trespass");
		assertTrue(PackTrap.roll(env, one) == PackTrap.roll(env, one), "the roll changes within a day");
	}

	/**
	 * R10-5, R10-12, R10-19, R11-3, R11-15, pure: the pack's band at night is where a wolf reads (16 to 24), in a fog the
	 * share of the drawn fog end (and never past the night band at night), by day in a fog the fog's alone; "seen" at night
	 * is 20 at most, in a fog 0.6 of the fog end; the call never takes more than six, whatever the config says; a spider's
	 * place on the ring is turned out of the player's look.
	 */
	@Test
	void theBandsAndTheSightAreWhatAPlayerPerceivesAndTheCallIsNeverAHorde() {
		Mc.boot();
		double[] night = Pack.band(false, true, Double.NaN);
		assertTrue(night[0] == 16.0 && night[1] == 24.0, "the night band: " + java.util.Arrays.toString(night));
		double[] thick = Pack.band(true, true, 24.0);
		assertTrue(Math.abs(thick[0] - 13.2) < 1.0E-6 && Math.abs(thick[1] - 16.8) < 1.0E-6, "a full fog at night: " + java.util.Arrays.toString(thick));
		double[] thin = Pack.band(true, true, 200.0);
		assertTrue(thin[0] == 16.0 && thin[1] == 24.0, "a thin fog at night stays the night band: " + java.util.Arrays.toString(thin));
		double[] day = Pack.band(true, false, 40.0);
		assertTrue(Math.abs(day[0] - 22.0) < 1.0E-6 && Math.abs(day[1] - 28.0) < 1.0E-6, "a fog by day: " + java.util.Arrays.toString(day));
		double[] far = Pack.band(true, false, 400.0);
		assertTrue(far[1] <= 30.0 && far[0] >= Pack.BAND_FLOOR, "a fog by day never past 30: " + java.util.Arrays.toString(far));
		assertTrue(Pack.CLOSING_MAX < night[1] && Pack.CLOSING_MIN >= Pack.BAND_FLOOR, "the closing is nearer than the band");
		assertTrue(Hunts.sightFor(false, true, 115.0, 44.0) == Hunts.NIGHT_SIGHT, "at night a wolf counts as seen within 20 at most");
		assertTrue(Math.abs(Hunts.sightFor(true, false, 24.0, 44.0) - 14.4) < 1.0E-6, "in a full fog 0.6 of the fog end");
		assertTrue(Math.abs(Hunts.sightFor(false, false, 115.0, 44.0) - 44.0) < 1.0E-6, "by day the view's own reach");
		assertTrue(Hunts.PLAIN_DISTANCE <= Hunts.NIGHT_SIGHT && night[0] <= Hunts.PLAIN_DISTANCE, "a wolf in the band can be plainly seen");
		Sc26Config cfg = new Sc26Config();
		assertTrue(cfg.maxMobs == 6 && CallTrap.most(cfg) == 6, "the call's default: " + cfg.maxMobs);
		cfg.maxMobs = 20;
		assertTrue(CallTrap.most(cfg) == Call.HARD_MAX && Call.HARD_MAX == 6, "a config of 20 took " + CallTrap.most(cfg));
		Sc26Config old = new Sc26Config();
		old.version = 1;
		old.maxMobs = 8;
		old.upgrade();
		assertTrue(old.version == Sc26Config.CURRENT && old.maxMobs == 6, "version 1's default 8 becomes 6: " + old.maxMobs);
		Sc26Config edited = new Sc26Config();
		edited.version = 1;
		edited.maxMobs = 5;
		edited.upgrade();
		assertTrue(edited.maxMobs == 5, "a hand edit is kept: " + edited.maxMobs);
		double look = 0.0;
		double clear = Math.toRadians(Call.SPIDER_CLEAR);
		for (int deg = -180; deg < 180; deg += 5) {
			double turned = Call.outOfLook(Math.toRadians(deg), look, clear);
			double off = Math.abs(Math.atan2(Math.sin(turned - look), Math.cos(turned - look)));
			assertTrue(off >= clear - 1.0E-9, "a spider's place " + deg + " stays in the look: " + Math.toDegrees(off));
			if (Math.abs(deg) >= Call.SPIDER_CLEAR) {
				assertTrue(Math.abs(turned - Math.toRadians(deg)) < 1.0E-9, "a place behind was moved: " + deg);
			}
		}
	}
}

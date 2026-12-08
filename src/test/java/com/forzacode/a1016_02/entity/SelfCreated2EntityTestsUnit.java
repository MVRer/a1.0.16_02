package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.entity.sc2.s27.CopyRules;
import com.forzacode.a1016_02.entity.sc2.s27.Sc27;
import com.forzacode.a1016_02.entity.sc2.s27.Sc27Config;
import com.forzacode.a1016_02.entity.sc2.s27.Sc27Data;
import com.forzacode.a1016_02.entity.sc2.s27.Sc27Rules;
import com.forzacode.a1016_02.entity.sc2.s27.Walk;
import com.forzacode.a1016_02.entity.sc2.s31.Apex;
import com.forzacode.a1016_02.entity.sc2.s31.InsideTrunks;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2EntityTests} (no world needed). */
class SelfCreated2EntityTestsUnit {
	/**
	 * 27 fits a viewer outdoors at night, dusk or in a fog that counts, alone, while another player is 160+ off, in another
	 * dimension, or under the ground (no sky, 12+ under the surface) out of vanilla's name range (72+); a friend at 100 on the
	 * surface does not count, nor one under the ground at 60, whose real name would show through the rock.
	 */
	@Test
	void sc27FitsOutdoorsAtNightAloneWhileSomeoneIsFarBelowOrElsewhere() {
		Sc27Config c = new Sc27Config();
		EntityConfig e = new EntityConfig();
		Sc27Rules.Where far = new Sc27Rules.Where(false, 200.0, 15, 0.0);
		Sc27Rules.Where surface100 = new Sc27Rules.Where(false, 100.0, 15, 0.0);
		Sc27Rules.Where deep80 = new Sc27Rules.Where(false, 80.0, 0, 20.0);
		Sc27Rules.Where deep60 = new Sc27Rules.Where(false, 60.0, 0, 20.0);
		Sc27Rules.Where shallow80 = new Sc27Rules.Where(false, 80.0, 0, 6.0);
		Sc27Rules.Where skyOver80 = new Sc27Rules.Where(false, 80.0, 9, 20.0);
		Sc27Rules.Where nether = Sc27Rules.Where.elsewhere();
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(far), c, e).isEmpty(), "night, alone, a friend 200 off");
		assertTrue(Sc27Rules.fit(9, 18000, false, true, List.of(far), c, e).isPresent(), "indoors (sky 9)");
		assertTrue(Sc27Rules.fit(15, 6000, false, true, List.of(far), c, e).isPresent(), "noon");
		assertTrue(Sc27Rules.fit(15, 6000, true, true, List.of(far), c, e).isEmpty(), "noon in a fog that counts");
		assertTrue(Sc27Rules.fit(15, 12600, false, true, List.of(far), c, e).isEmpty(), "dusk");
		assertTrue(Sc27Rules.fit(15, 18000, false, false, List.of(far), c, e).isPresent(), "someone within 48");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(), c, e).isPresent(), "nobody else");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(surface100), c, e).isPresent(), "a friend at 100 on the surface");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(deep80), c, e).isEmpty(), "a friend 20 under the ground, 80 off");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(deep60), c, e).isPresent(), "a friend under the ground within the name's range");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(shallow80), c, e).isPresent(), "a friend only 6 under the surface");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(skyOver80), c, e).isPresent(), "a friend with sky over them");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(nether), c, e).isEmpty(), "a friend in the Nether");
		assertTrue(Sc27Rules.fit(15, 18000, false, true, List.of(surface100, nether), c, e).isEmpty(), "one of two away");
		assertTrue(Sc27Rules.UNDERGROUND_MIN > Sc27Rules.NAME_RANGE && Sc27Rules.NAME_REACH < Sc27Rules.NAME_RANGE, "the name's numbers");
	}

	/** Once shown, the other player stays away (no end) until nearer than 100, or out of the ground within 68. */
	@Test
	void sc27StaysOnUntilTheOtherComesNear() {
		Sc27Config c = new Sc27Config();
		assertTrue(Sc27Rules.stillAway(new Sc27Rules.Where(false, 120.0, 15, 0.0), c), "120 off ended it");
		assertFalse(Sc27Rules.stillAway(new Sc27Rules.Where(false, 90.0, 15, 0.0), c), "90 off on the surface kept it");
		assertTrue(Sc27Rules.stillAway(new Sc27Rules.Where(false, 75.0, 0, 8.0), c), "still under the ground at 75 ended it");
		assertFalse(Sc27Rules.stillAway(new Sc27Rules.Where(false, 75.0, 12, 8.0), c), "out of the ground at 75 kept it");
		assertFalse(Sc27Rules.stillAway(new Sc27Rules.Where(false, 60.0, 0, 20.0), c), "within the name's range kept it");
		assertTrue(Sc27Rules.stillAway(Sc27Rules.Where.elsewhere(), c), "another dimension ended it");
	}

	/** Once every 3 in-game days per viewer, 4 in a world; the record saves and loads. */
	@Test
	void sc27CapsAreDaysApartPerViewerAndAFewPerWorld() {
		Sc27Config c = new Sc27Config();
		assertTrue(Sc27Rules.caps(-1, 10, 0, c).isEmpty(), "never had it");
		assertTrue(Sc27Rules.caps(9, 10, 0, c).isPresent(), "a day ago");
		assertTrue(Sc27Rules.caps(8, 10, 0, c).isPresent(), "two days ago");
		assertTrue(Sc27Rules.caps(7, 10, 0, c).isEmpty(), "three days ago");
		assertTrue(Sc27Rules.caps(-1, 10, 4, c).isPresent(), "four in the world");
		Sc27Data data = new Sc27Data();
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();
		data.record(a, 3);
		data.record(b, 5);
		data.record(a, 9);
		Sc27Data back = Sc27Data.roundTrip(data);
		assertTrue(back.lastDay(a) == 9 && back.lastDay(b) == 5 && back.count() == 3 && back.lastDay(UUID.randomUUID()) == -1,
				"the record did not come back: " + back.days() + " " + back.count());
	}

	/**
	 * The band: without a fog that limits it, the far part of 36 to the name's reach; with one, 0.6 to 0.8 of the drawn fog end
	 * within it; none when the fog is too thick for it.
	 */
	@Test
	void sc27BandFollowsTheFogAndTheName() {
		Sc27Config c = new Sc27Config();
		Sc27Rules.Band clear = Sc27Rules.band(Double.NaN, c);
		assertTrue(clear.outer() == Sc27Rules.NAME_REACH && clear.inner() == Sc27Rules.NAME_REACH - Sc27Rules.FAR_PART && !clear.empty(), "clear " + clear);
		assertTrue(Sc27Rules.band(300.0, c).equals(clear), "a far fog changed it");
		Sc27Rules.Band fog = Sc27Rules.band(60.0, c);
		assertTrue(Math.abs(fog.outer() - 48.0) < 1.0E-9 && Math.abs(fog.inner() - 36.0) < 1.0E-9, "fog end 60: " + fog);
		assertTrue(Sc27Rules.band(40.0, c).empty(), "fog end 40 left a band");
		Sc27Config narrow = new Sc27Config();
		narrow.distanceMax = 44.0;
		Sc27Rules.Band n = Sc27Rules.band(Double.NaN, narrow);
		assertTrue(n.outer() == 44.0 && n.inner() == 36.0, "a nearer distanceMax: " + n);
		assertTrue(Sc27Rules.offFacing(0.0, 60.0) && Sc27Rules.offFacing(0.0, -45.0) && !Sc27Rules.offFacing(0.0, 20.0)
				&& !Sc27Rules.offFacing(0.0, 120.0) && Sc27Rules.offFacing(170.0, -110.0), "off the facing");
	}

	/** {@code sc_27}: MINOR, Traces, FOG and UNSHARED, WATCHER, no fake. */
	@Test
	void sc27CardHasItsShape() {
		Mc.mod();
		EventCard card = CardRegistry.get(Sc27.CARD_ID).orElseThrow(() -> new AssertionError("no card " + Sc27.CARD_ID));
		assertTrue(card.tier() == Tier.MINOR && card.earliestStage() == Stage.TRACES && card.tags().equals(Set.of(CardTag.FOG, CardTag.UNSHARED))
				&& card.habits().equals(Set.of(Habit.WATCHER)) && !card.hasFake(), "sc_27's shape");
	}

	/**
	 * The copy's rules on the client: seen while on the screen and within the name's range whatever is between; past it only in
	 * plain sight, not fogged out, not lost in the dark; looked at in the screen's middle third; put there only well off the
	 * screen. Standing: the viewer near makes it go (gone unseen, else off), the look and the end make it walk off.
	 */
	@Test
	void sc27CopyIsSeenByItsNameOrItsBody() {
		ScreenshotSpot.View view = new ScreenshotSpot.View(new Vec3(0.0, 1.62, 0.0), 0.0F, 0.0F, 70.0, 16.0 / 9.0, 720);
		Vec3 ahead = new Vec3(0.0, 0.0, 40.0);
		assertTrue(CopyRules.onScreen(view, ahead, CopyRules.ON_SCREEN_MARGIN) && CopyRules.middleThird(view, ahead), "straight ahead");
		assertTrue(CopyRules.seen(true, 40.0, false, 1.0, 0, 30.0), "its name within 64 is not seen");
		assertFalse(CopyRules.seen(true, 80.0, false, 0.0, 15, 30.0), "behind a hill past 64 is seen");
		assertTrue(CopyRules.seen(true, 80.0, true, 0.5, 15, 30.0), "in plain sight at 80 is not seen");
		assertFalse(CopyRules.seen(true, 80.0, true, 0.95, 15, 30.0), "in the fog's end is seen");
		assertFalse(CopyRules.seen(true, 90.0, true, 0.2, 2, 10.0), "lost in the dark is seen");
		assertFalse(CopyRules.seen(false, 20.0, true, 0.0, 15, 80.0), "off the screen is seen");
		Vec3 behind = new Vec3(0.0, 0.0, -40.0);
		assertFalse(CopyRules.onScreen(view, behind, CopyRules.ON_SCREEN_MARGIN), "behind the camera on the screen");
		Vec3 aside45 = new Vec3(-40.0, 0.0, 40.0);
		assertTrue(CopyRules.onScreen(view, aside45, 0.0) && !CopyRules.middleThird(view, aside45), "45 degrees aside");
		Vec3 aside62 = new Vec3(-40.0 * Math.tan(Math.toRadians(62.0)), 0.0, 40.0);
		assertFalse(CopyRules.onScreen(view, aside62, CopyRules.APPEAR_MARGIN), "62 degrees aside would pop in");
		assertTrue(CopyRules.standing(true, 20.0, 28.0, 0, 60, 10, 500, false) == CopyRules.Next.LEAVE, "near and seen");
		assertTrue(CopyRules.standing(false, 20.0, 28.0, 0, 60, 10, 500, false) == CopyRules.Next.GONE, "near and unseen");
		assertTrue(CopyRules.standing(true, 50.0, 28.0, 60, 60, 10, 500, false) == CopyRules.Next.LEAVE, "looked at");
		assertTrue(CopyRules.standing(true, 50.0, 28.0, 59, 60, 10, 500, false) == CopyRules.Next.STAY, "not looked at long enough");
		assertTrue(CopyRules.standing(false, 50.0, 28.0, 0, 60, 500, 500, false) == CopyRules.Next.GONE, "its life over, unseen");
		assertTrue(CopyRules.standing(true, 50.0, 28.0, 0, 60, 500, 500, false) == CopyRules.Next.LEAVE, "its life over, seen");
		assertTrue(CopyRules.standing(true, 50.0, 28.0, 0, 60, 10, 500, true) == CopyRules.Next.LEAVE, "ended, seen");
		assertTrue(CopyRules.standing(false, 50.0, 28.0, 0, 60, 10, 500, true) == CopyRules.Next.GONE, "ended, unseen");
		// R10-8: never seen, it stands up to 40 s; seen late, long enough to be looked at.
		assertTrue(CopyRules.life(500, 60, -1) == CopyRules.UNSEEN_LIFE_TICKS && CopyRules.life(500, 60, 100) == 500
				&& CopyRules.life(500, 60, 700) == 780, "its life: " + CopyRules.life(500, 60, 700));
		assertTrue(CopyRules.standing(false, 50.0, 28.0, 0, 60, 600, CopyRules.life(500, 60, -1), false) == CopyRules.Next.STAY,
				"unseen at 30 s it is gone already");
		assertTrue(CopyRules.ghost(5.0) && !CopyRules.ghost(7.0) && CopyRules.SPRINT > Walk.SPEED && CopyRules.SPRINT_JUMP > CopyRules.SPRINT,
				"caught up with, and the run");
	}

	/** Every sighting rule holds for 31: one a day (shared with every other sighting), never the same variant twice, 300 apart. */
	@Test
	void sc31DayRulesAreSharedWithEverySighting() {
		Mc.boot();
		EntityData data = new EntityData();
		var pacing = ModConfig.pacing();
		GlobalPos here = GlobalPos.of(Level.OVERWORLD, new BlockPos(0, 64, 0));
		GlobalPos far = GlobalPos.of(Level.OVERWORLD, new BlockPos(5000, 64, 0));
		assertTrue(Apex.dayRules(data, 5, Variant.APEX, here, pacing).isEmpty(), "a fresh world");
		data.recordSighting(Variant.RIDGE.shortName(), here, 5);
		assertTrue(Apex.dayRules(data, 5, Variant.APEX, far, pacing).orElse("").equals("already one today"), "a ridge today let 31 through");
		assertTrue(Apex.dayRules(data, 6, Variant.APEX, far, pacing).isEmpty(), "the next day");
		data.recordSighting(Variant.APEX.shortName(), far, 6);
		assertTrue(!data.dayAllows(6, pacing.sightingsPerDayMax), "31 is not the day's sighting for the others");
		assertTrue(Apex.dayRules(data, 7, Variant.APEX, here, pacing).orElse("").equals("same variant as last time"), "31 twice running");
		assertTrue(Apex.dayRules(data, 7, Variant.INSIDE_TRUNKS, GlobalPos.of(Level.OVERWORLD, new BlockPos(5100, 64, 0)), pacing).orElse("")
				.equals("too close to the last sighting"), "300 apart");
		EntityConfig e = new EntityConfig();
		assertTrue(SightingRules.duskSky(12600, false, e) && !SightingRules.duskSky(6000, false, e) && !SightingRules.duskSky(18000, false, e),
				"the ridge's dusk");
	}

	/** {@code sc_31}: MINOR, Traces, SIGHTING, WATCHER, a fake; {@code sc_31c}: MINOR, Proximity, SIGHTING, STRIPPER, no fake. */
	@Test
	void sc31CardsHaveTheirShapes() {
		Mc.mod();
		EventCard top = CardRegistry.get(Apex.CARD_ID).orElseThrow(() -> new AssertionError("no card " + Apex.CARD_ID));
		EventCard inside = CardRegistry.get(InsideTrunks.CARD_ID).orElseThrow(() -> new AssertionError("no card " + InsideTrunks.CARD_ID));
		assertTrue(top.tier() == Tier.MINOR && top.earliestStage() == Stage.TRACES && top.tags().equals(Set.of(CardTag.SIGHTING))
				&& top.habits().equals(Set.of(Habit.WATCHER)) && top.hasFake(), "sc_31's shape");
		assertTrue(inside.tier() == Tier.MINOR && inside.earliestStage() == Stage.PROXIMITY && inside.tags().equals(Set.of(CardTag.SIGHTING))
				&& inside.habits().equals(Set.of(Habit.STRIPPER)) && !inside.hasFake(), "sc_31c's shape");
		assertTrue(CardRegistry.get(Variant.APEX.cardId()).isEmpty() && CardRegistry.get(Variant.INSIDE_TRUNKS.cardId()).isEmpty(),
				"a sighting_* card for a given variant");
	}
}

package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link TwoPlayerFigureGameTests} (no world needed). */
class TwoPlayerFigureGameTestsUnit {
	/** His run beats the fastest chaser, not just the nearest: a slow near walker and a fast far sprinter. */
	@Test
	void heOutrunsTheFastestChaser() {
		Mc.boot();
		Chase walker = new Chase();
		Chase sprinter = new Chase();
		Chase leaving = new Chase();
		for (int t = 0; t <= Chase.WINDOW; t++) {
			walker.update(t * 0.2, 0.0, 15.0 - t * 0.2); // 4 blocks/s, closing
			sprinter.update(t * 0.4, 5.0, 30.0 - t * 0.4); // 8 blocks/s, closing
			leaving.update(t * 0.45, 9.0, 20.0 + t * 0.45); // 9 blocks/s, running off
		}
		double fastest = SightingRules.chaserSpeed(List.of(walker, sprinter, leaving), walker);
		assertTrue(Math.abs(fastest - sprinter.speed()) < 1.0E-9, "chaser speed " + fastest + ", the sprinter runs " + sprinter.speed());
		EntityConfig config = new EntityConfig();
		double run = SightingRules.runSpeed(config.baseRunSpeed, fastest, config.outrunFactor, config.maxRunSpeed);
		assertTrue(run > sprinter.speed(), "he runs " + run + ", the sprinter " + sprinter.speed());
		assertTrue(SightingRules.chaserSpeed(List.of(leaving), null) == 0.0, "someone running away counts as a chaser");
		assertTrue(SightingRules.chaserSpeed(List.of(), walker) == walker.speed(), "the nearest player's speed is not the floor");

		// He leaves away from everyone, never toward the other player.
		Vec3 him = Vec3.ZERO;
		Vec3 a = new Vec3(-5.0, 0.0, 0.0);
		Vec3 b = new Vec3(0.0, 0.0, -20.0);
		Vec3 away = HimEntity.awayFrom(him, List.of(a, b), new Vec3(1, 0, 0));
		assertTrue(away.dot(him.subtract(a).normalize()) > 0.5 && away.dot(him.subtract(b).normalize()) > 0.0, "he leaves toward someone: " + away);
	}

	/** The rush passes the chaser, and never within the offset of anyone else: a bystander in his line stops the pass. */
	@Test
	void theRushNeverPassesAnyoneElse() {
		double offset = 2.0;
		Vec3 him = new Vec3(0.0, 64.0, 12.0);
		Vec3 chaser = Vec3.ZERO.add(0.0, 64.0, 0.0);
		Vec3 velocity = new Vec3(0.0, 0.0, 1.0); // flying straight at him
		Rush rush = Rush.toward(him, chaser, Rush.sideAwayFrom(him, chaser, velocity), offset);
		assertTrue(rush != null, "no rush");
		List<Rush.Step> path = Rush.toward(him, chaser, rush.side(), offset).simulate(him, chaser, velocity, 0.45, offset + 4.0);
		assertTrue(path.size() > 4, "no pass simulated");
		assertTrue(Rush.passesClear(path, List.of(), offset), "a pass with nobody else is not clear");
		Rush.Step middle = path.get(path.size() / 2);
		assertFalse(Rush.passesClear(path, List.of(new Rush.Bystander(middle.him(), Vec3.ZERO)), offset), "a pass through someone standing in his line");
		assertFalse(Rush.passesClear(path, List.of(new Rush.Bystander(middle.him().add(1.0, 0.0, 0.0), Vec3.ZERO)), offset),
				"a pass a block from someone");
		Vec3 aside = middle.him().add(middle.outward().scale(12.0));
		assertTrue(Rush.passesClear(path, List.of(new Rush.Bystander(aside, Vec3.ZERO)), offset), "someone well clear of the line stops the pass");
		assertFalse(Rush.clearOf(middle.him(), List.of(new Rush.Bystander(middle.him().add(0.0, 0.0, -1.0), new Vec3(0.0, 0.0, 0.5))), offset),
				"a step into someone walking into his line");
		assertTrue(Rush.clearOf(middle.him(), List.of(new Rush.Bystander(aside, Vec3.ZERO)), offset), "a clear step refused");
	}

	/**
	 * The way out with A at (0, -5) and B at (0, 20): the push away from both points straight at B, so the way he takes
	 * is not the push but the first that keeps clear of everyone: never toward B, never back toward A.
	 */
	@Test
	void theWayOutNeverPointsAtSomeoneElse() {
		Mc.boot();
		Vec3 him = Vec3.ZERO;
		Vec3 a = new Vec3(0.0, 0.0, -5.0);
		Vec3 b = new Vec3(0.0, 0.0, 20.0);
		List<Vec3> both = List.of(a, b);
		Vec3 toA = a.subtract(him).normalize();
		Vec3 toB = b.subtract(him).normalize();
		Vec3 push = HimEntity.awayFrom(him, both, new Vec3(1.0, 0.0, 0.0));
		assertTrue(push.dot(toB) > 0.99, "the push no longer points at B, so this checks nothing: " + push);
		double ahead = 14.5;
		double keep = 18.0;
		List<Vec3> targets = new ArrayList<>();
		for (double turn : HimEntity.WIDE_TURNS) {
			targets.add(him.add(HimEntity.turned(push, turn).scale(ahead)));
		}
		Vec3 first = HimEntity.clearestFirst(him, targets, both, keep).getFirst();
		Vec3 way = first.subtract(him).normalize();
		assertTrue(way.dot(toB) <= 1.0E-6 && way.dot(toA) <= 1.0E-6, "he leaves toward someone: " + way);
		assertTrue(HimEntity.clearance(List.of(him, first), both, keep) >= -1.0E-6, "the way out is not clear: " + way);
		// A leg through B, or one ending 10 blocks short of B, is refused; for A, 5 blocks off, any step closer is.
		assertTrue(HimEntity.clearance(List.of(him, new Vec3(0.0, 0.0, 25.0)), both, keep) < -17.0, "a leg through B counts as clear");
		assertTrue(HimEntity.clearance(List.of(him, new Vec3(0.0, 0.0, 10.0)), both, keep) < 0.0, "a leg toward B counts as clear");
		assertTrue(HimEntity.clearance(List.of(him, new Vec3(1.0, 0.0, -1.0)), List.of(a), keep) < 0.0, "a step toward A counts as clear");
		assertTrue(HimEntity.clearance(List.of(him, new Vec3(14.5, 0.0, 0.0)), List.of(a), keep) >= -1.0E-6, "a step across from A refused");
		// Hemmed in (someone on every side, all close): the way out is still the one that keeps clearest.
		List<Vec3> around = List.of(new Vec3(0.0, 0.0, -5.0), new Vec3(0.0, 0.0, 6.0), new Vec3(-7.0, 0.0, 0.0), new Vec3(8.0, 0.0, 0.0));
		List<Vec3> ordered = HimEntity.clearestFirst(him, targets, around, keep);
		for (Vec3 other : ordered) {
			assertTrue(HimEntity.clearance(List.of(him, ordered.getFirst()), around, keep) >= HimEntity.clearance(List.of(him, other), around, keep) - 1.0E-9,
					"a clearer way out comes later: " + other);
		}
	}
}

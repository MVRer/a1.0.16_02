package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link RushAndDimensionGameTests} (no world needed). */
class RushAndDimensionGameTestsUnit {
	/** The chaser's velocity each tick, from the tick and both positions. */
	private interface Steer {
		Vec3 velocity(int tick, Vec3 him, Vec3 player);
	}

	/** What a simulated rush did. */
	private record Run(double closestAfterHisStep, double closestBeforeHisStep, double closestToPredicted, boolean passed, double finalDistance,
			double firstStepToward) {
	}

	private static double flat(Vec3 a, Vec3 b) {
		return Rush.flat(a.subtract(b)).length();
	}

	/**
	 * Each tick: the player moves, then he takes his step against where the player is now and their velocity.
	 * Records the closest he ends a step to the player, the closest the player's next position comes to where he
	 * stands (the gap he leaves for the player's own move), and the closest to where the player was predicted to be.
	 */
	private static Run simulate(Vec3 him0, Vec3 player0, Steer steer, double offset, double step, int ticks) {
		Vec3 him = him0;
		Vec3 player = player0;
		Rush rush = Rush.toward(him, player, Rush.sideAwayFrom(him, player, steer.velocity(0, him, player)), offset);
		double afterStep = Double.MAX_VALUE;
		double beforeStep = Double.MAX_VALUE;
		double predicted = Double.MAX_VALUE;
		double firstToward = Double.NaN;
		for (int i = 0; i < ticks; i++) {
			Vec3 v = Rush.flat(steer.velocity(i, him, player));
			player = player.add(v);
			beforeStep = Math.min(beforeStep, flat(him, player));
			Vec3 next = rush.step(him, player, v, step);
			if (i == 0) {
				Vec3 moved = Rush.flat(next.subtract(him));
				Vec3 toPlayer = Rush.flat(player.subtract(him));
				firstToward = moved.dot(toPlayer) / (moved.length() * toPlayer.length());
			}
			afterStep = Math.min(afterStep, flat(next, player));
			predicted = Math.min(predicted, Rush.distanceToSegment(next, player, player.add(v)));
			him = next;
		}
		return new Run(afterStep, beforeStep, predicted, rush.passed(), flat(him, player), firstToward);
	}

	@Test
	void theRushNeverComesWithinThePassOffset() {
		EntityConfig config = new EntityConfig();
		assertTrue(config.rushTriggerDistance == 10 && config.rushPassOffset() == 2.0, "D-037 defaults");
		config.rushPassOffset = 0.5;
		assertTrue(config.rushPassOffset() == Rush.MIN_OFFSET, "a pass closer than 1.5 blocks was allowed");
		// The trigger: a chaser he cannot outrun, closing in fast, within the distance. Never someone on foot.
		assertTrue(SightingRules.rushes(9.0, 10, 30.0, 21.0, 1.1, 9.0, 3.5), "elytra at 9 blocks");
		assertTrue(SightingRules.rushes(9.9, 10, 10.9, 4.0, 1.1, 9.0, 3.5), "creative flight at 9.9 blocks");
		assertFalse(SightingRules.rushes(10.5, 10, 30.0, 21.0, 1.1, 9.0, 3.5), "elytra at 10.5 blocks");
		assertFalse(SightingRules.rushes(6.0, 10, 7.1, 7.1, 1.1, 9.0, 3.5), "a sprint-jumping player on foot");
		assertFalse(SightingRules.rushes(6.0, 10, 30.0, -5.0, 1.1, 9.0, 3.5), "flying away from him");
		assertFalse(SightingRules.rushes(6.0, 10, 30.0, 2.0, 1.1, 9.0, 3.5), "flying past him, barely closing");
		assertFalse(SightingRules.rushes(Double.NaN, 10, 30.0, 21.0, 1.1, 9.0, 3.5), "an unknown distance");

		double step = config.maxRunSpeed / 20.0;
		Vec3 origin = Vec3.ZERO;
		List<String> constant = List.of("head-on elytra", "oblique", "horse", "strafing", "hovering");
		for (double offset : new double[] {Rush.MIN_OFFSET, 2.0}) {
			List<Run> straight = List.of(
					simulate(origin, new Vec3(0, 0, 12), (i, h, p) -> new Vec3(0, 0, -1.5), offset, step, 60),
					simulate(origin, new Vec3(9, 0, 8), (i, h, p) -> new Vec3(-9, 0, -8).normalize().scale(1.2), offset, step, 60),
					simulate(origin, new Vec3(0, 0, 10), (i, h, p) -> new Vec3(0, 0, -0.6), offset, step, 80),
					simulate(origin, new Vec3(-6, 0, 5), (i, h, p) -> new Vec3(1.0, 0, -0.3), offset, step, 60),
					simulate(origin, new Vec3(0, 0, 5), (i, h, p) -> Vec3.ZERO, offset, step, 60));
			for (int i = 0; i < straight.size(); i++) {
				Run run = straight.get(i);
				String what = constant.get(i) + " at offset " + offset + ": " + run;
				assertTrue(run.closestAfterHisStep() >= offset - 1.0E-6, "his step ended inside the offset, " + what);
				// The player keeps their course, so even before his next step he is never inside the offset.
				assertTrue(run.closestBeforeHisStep() >= offset - 1.0E-6,
						"inside the offset between steps, " + what);
				assertTrue(run.passed() && run.finalDistance() >= offset + 2.0, "never got past, " + what);
			}
			// Running at the player: his first step heads at them (within about 25 degrees).
			assertTrue(straight.getFirst().firstStepToward() > 0.9, "the first step is not at the player: " + straight.getFirst());
			// A player steering into him every tick: his own steps still never end inside the offset.
			Run homing = simulate(origin, new Vec3(2, 0, 9), (i, h, p) -> Rush.flat(h.subtract(p)).normalize().scale(1.5), offset, step, 60);
			assertTrue(homing.closestAfterHisStep() >= offset - 1.0E-6 && homing.closestToPredicted() >= offset - 1.0E-6, "homing: " + homing);
			// Random chases: any start, any speed up to a fast elytra, swerving.
			RandomSource random = RandomSource.create(1016);
			for (int n = 0; n < 300; n++) {
				double angle = random.nextDouble() * Math.PI * 2;
				double distance = offset + 0.5 + random.nextDouble() * 9.0;
				Vec3 start = new Vec3(Math.cos(angle) * distance, 0, Math.sin(angle) * distance);
				double speed = random.nextDouble() * 1.6;
				double heading = angle + Math.PI + (random.nextDouble() - 0.5) * 1.5;
				double swerve = (random.nextDouble() - 0.5) * 0.4;
				Run run = simulate(origin, start, (i, h, p) -> new Vec3(Math.cos(heading + swerve * i), 0, Math.sin(heading + swerve * i)).scale(speed),
						offset, step, 60);
				assertTrue(run.closestAfterHisStep() >= offset - 1.0E-6 && run.closestToPredicted() >= offset - 1.0E-6,
						"random chase " + n + " (start " + start + ", speed " + speed + "): " + run);
			}
		}
		// Planning: a side whose path is not walkable is not taken; with neither, no rush.
		Vec3 player = new Vec3(0, 0, 9);
		Vec3 v = new Vec3(0, 0, -1.5);
		assertTrue(Rush.plan(origin, player, v, 2.0, step, path -> true).isPresent(), "no rush on open ground");
		Optional<Rush> eastOnly = Rush.plan(origin, player, v, 2.0, step, path -> path.stream().allMatch(s -> s.him().x >= -0.3));
		assertTrue(eastOnly.isPresent() && eastOnly.get().side() == 1, "did not take the open side: " + eastOnly.map(Rush::side).orElse(0));
		assertTrue(Rush.plan(origin, player, v, 2.0, step, path -> false).isEmpty(), "a rush with nowhere to run");
		assertTrue(Rush.plan(origin, new Vec3(0.5, 0, 1.0), v, 2.0, step, path -> true).isEmpty(), "a rush from inside the offset");
	}
}

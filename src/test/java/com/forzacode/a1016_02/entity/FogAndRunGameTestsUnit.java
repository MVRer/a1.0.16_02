package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link FogAndRunGameTests} (no world needed). */
class FogAndRunGameTestsUnit {
	private static boolean close(double a, double b, double tolerance) {
		return Math.abs(a - b) <= tolerance;
	}

	@Test
	void clientSendsTheFogEndOnChangeAndEveryHalfSecond() {
		// The fog the client draws is the nearer of the environmental and the render-distance fog end.
		assertTrue(FogReport.visibleEnd(1024.0F, 192.0F) == 192.0F && FogReport.visibleEnd(40.0F, 192.0F) == 40.0F, "visible end");
		assertTrue(FogReport.visibleEnd(Float.MAX_VALUE, 160.0F) == 160.0F && FogReport.visibleEnd(Float.NaN, 96.0F) == 96.0F
				&& FogReport.visibleEnd(55.0F, 0.0F) == 55.0F && Float.isNaN(FogReport.visibleEnd(Float.NaN, -1.0F)), "unusable ends");
		// First report at once; then only on a change of more than 2 blocks, or after half a second.
		assertTrue(FogReport.shouldSend(Float.NaN, 55.0F, 0), "the first report waits");
		assertFalse(FogReport.shouldSend(55.0F, 56.5F, 3), "sent a 1.5-block change before the heartbeat");
		assertTrue(FogReport.shouldSend(55.0F, 52.5F, 1), "a 2.5-block change waits for the heartbeat");
		assertTrue(FogReport.shouldSend(55.0F, 55.0F, FogReport.HEARTBEAT_TICKS) && FogReport.HEARTBEAT_TICKS == 10, "no heartbeat every 0.5 s");
		assertFalse(FogReport.shouldSend(Float.NaN, Float.NaN, 50) || FogReport.shouldSend(55.0F, 0.0F, 50)
				|| FogReport.shouldSend(55.0F, Float.POSITIVE_INFINITY, 50), "sent something that is not a fog end");
		// The payload: its id, and the value survives the wire.
		assertTrue(FogEndPayload.TYPE.id().toString().equals("a1016_02:entity/fog_end"), "payload id " + FogEndPayload.TYPE.id());
		ByteBuf buf = Unpooled.buffer();
		FogEndPayload.CODEC.encode(buf, new FogEndPayload(55.25F));
		assertTrue(FogEndPayload.CODEC.decode(buf).blocks() == 55.25F, "the payload does not round-trip");
	}

	@Test
	void theRunAlwaysOutpacesTheChaser() {
		EntityConfig config = new EntityConfig();
		assertTrue(config.baseRunSpeed == 5.8 && config.outrunFactor == 1.1 && config.maxRunSpeed == 9.0, "defaults");
		double base = config.baseRunSpeed;
		double max = config.maxRunSpeed;
		// Standing, walking: his own run. Sprinting, sprint-jumping: 10% faster than you.
		assertTrue(SightingRules.runSpeed(base, 0.0, 1.1, max) == base && SightingRules.runSpeed(base, 4.317, 1.1, max) == base, "base run");
		assertTrue(close(SightingRules.runSpeed(base, 5.612, 1.1, max), 6.1732, 1.0E-9), "sprinting");
		assertTrue(close(SightingRules.runSpeed(base, 7.1, 1.1, max), 7.81, 1.0E-9), "sprint-jumping");
		// Never past the cap (elytra and horses are a later task), and the cap wins over the base.
		assertTrue(SightingRules.runSpeed(base, 30.0, 1.1, max) == max && SightingRules.runSpeed(12.0, 0.0, 1.1, max) == max, "cap");
		for (double chaser = 0.0; chaser * 1.1 <= max; chaser += 0.05) {
			double run = SightingRules.runSpeed(base, chaser, 1.1, max);
			assertTrue(run >= chaser * 1.1 - 1.0E-9 && run > chaser, "caught at " + chaser + ": " + run);
		}
		assertTrue(SightingRules.runSpeed(base, Double.NaN, 1.1, max) == base && SightingRules.runSpeed(base, 6.0, 0.5, max) == 6.0,
				"bad inputs (an unknown chaser, a factor under 1)");
		// The speed modifier that gives a speed on flat ground, and back. The old run (1.45) was 5.8 blocks/s.
		for (double v : new double[] {1.0, 4.317, 5.8, 7.81, 9.0, 20.0}) {
			assertTrue(close(SightingRules.groundSpeed(SightingRules.speedModifier(v, HimEntity.BASE_SPEED), HimEntity.BASE_SPEED), v, 1.0E-9),
					"modifier round trip at " + v);
		}
		assertTrue(close(SightingRules.speedModifier(5.8, HimEntity.BASE_SPEED), 1.45, 0.005), "the old run speed moved");
		// A walker breaks into the run when you close in fast (a sprint, not a walk) or come within the flee distance.
		assertFalse(SightingRules.breaksIntoRun(3.0, config.closeInFastSpeed, false), "walking after him broke into a run");
		assertTrue(SightingRules.breaksIntoRun(4.3, config.closeInFastSpeed, false) && SightingRules.breaksIntoRun(0.0, config.closeInFastSpeed, true),
				"a sprint or the flee distance did not");
		// Standing still (stare back, hiding), he runs before anyone gets within 4 blocks.
		assertFalse(SightingRules.wouldBeReached(18.0, 4.3, 2.0) || SightingRules.wouldBeReached(30.0, 0.0, 2.0)
				|| SightingRules.wouldBeReached(10.0, -2.0, 2.0), "ran from someone who would not reach him");
		assertTrue(SightingRules.wouldBeReached(9.6, 4.3, 2.0) && SightingRules.wouldBeReached(12.0, 7.1, 2.0)
				&& SightingRules.wouldBeReached(3.9, 0.0, 0.0), "stood while someone reached him");
	}

	@Test
	void chaseSpeedIsAveragedAndIgnoresTeleports() {
		// Sprinting straight at him, 0.2806 blocks a tick.
		Chase sprint = new Chase();
		double x = 0.0;
		for (int i = 0; i < 30; i++) {
			sprint.update(x, 0.0, 40.0 - x);
			x += 0.2806;
		}
		assertTrue(close(sprint.speed(), 5.612, 1.0E-6) && close(sprint.closingSpeed(), 5.612, 1.0E-6), "sprint: " + sprint.speed());
		// Packets bunching up (two moves, then none) still average out.
		Chase bunched = new Chase();
		x = 0.0;
		for (int i = 0; i < 30; i++) {
			bunched.update(x, 0.0, 40.0 - x);
			x += i % 2 == 0 ? 0.0 : 0.5612;
		}
		assertTrue(close(bunched.speed(), 5.612, 0.6), "bunched packets: " + bunched.speed());
		// Strafing past him: fast, but not closing in.
		Chase strafe = new Chase();
		for (int i = 0; i < 30; i++) {
			strafe.update(0.0, i * 0.2806, 30.0);
		}
		assertTrue(close(strafe.speed(), 5.612, 1.0E-6) && strafe.closingSpeed() == 0.0, "strafe: " + strafe.closingSpeed());
		// A teleport is not a sprint: the window starts over.
		Chase teleport = new Chase();
		teleport.update(0.0, 0.0, 40.0);
		teleport.update(0.1, 0.0, 39.9);
		teleport.update(500.0, 0.0, 400.0);
		assertTrue(teleport.speed() == 0.0, "a teleport counted as speed: " + teleport.speed());
		teleport.update(500.2, 0.0, 400.0);
		assertTrue(close(teleport.speed(), 4.0, 1.0E-6), "after a teleport: " + teleport.speed());
	}
}

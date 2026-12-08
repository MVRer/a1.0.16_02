package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import com.forzacode.a1016_02.core.FogLimits;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.testing.Mc;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SightingRuleGameTests} (no world needed). */
class SightingRuleGameTestsUnit {
	/** Atmosphere's default: fog end at full dusk fog. */
	private static final double DUSK_MIN = 24;

	/** A band at dusk (time 13000, where the dusk fog applies in full) with atmosphere's default shape. */
	static FogEdge edge(int clientChunks, int serverChunks, int simulationChunks, double duskFog, double reported, boolean close, EntityConfig config) {
		FogLimits.Result fog = FogLimits.of(clientChunks, serverChunks, (float) duskFog, 13000L, new FogLimits.Shape(DUSK_MIN, 0.55));
		return FogEdge.compute(fog, simulationChunks, reported, close, config);
	}

	/** A band at dusk like {@link #edge}, for one kind of band. */
	static FogEdge edge(int clientChunks, int serverChunks, int simulationChunks, double duskFog, double reported, FogEdge.Kind kind, EntityConfig config) {
		FogLimits.Result fog = FogLimits.of(clientChunks, serverChunks, (float) duskFog, 13000L, new FogLimits.Shape(DUSK_MIN, 0.55));
		return FogEdge.compute(fog, simulationChunks, reported, kind, config);
	}

	private static boolean near(double a, double b) {
		return Math.abs(a - b) < 1.0E-6;
	}

	/** D-035's band as it was before the trunk fix, for {@link #everyOtherVariantKeepsItsBand}. */
	private static double[] bandBeforeTheTrunkFix(double limit, boolean close, int simulationChunks, EntityConfig config) {
		double fa = close ? config.closeFractionMin : config.normalFractionMin;
		double fb = close ? config.closeFractionMax : config.normalFractionMax;
		double a = Double.isNaN(fa) ? 0.5 : Mth.clamp(fa, 0.05, 1.0);
		double b = Double.isNaN(fb) ? 0.5 : Mth.clamp(fb, 0.05, 1.0);
		double inner = limit * Math.min(a, b);
		double outer = limit * Math.max(a, b);
		if (close) {
			double lo = Math.min(config.closeMinDistance, config.closeMaxDistance);
			double hi = Math.max(config.closeMinDistance, config.closeMaxDistance);
			inner = Mth.clamp(inner, lo, hi);
			outer = Mth.clamp(outer, lo, hi);
			if (outer - inner < 2.0) {
				outer = Math.min(hi, inner + 2.0);
				inner = Math.max(lo, Math.min(inner, outer - 2.0));
			}
		}
		outer = Math.min(Math.min(outer, limit - config.edgeMarginBlocks), config.maxSpawnDistance);
		if (simulationChunks > 0) {
			outer = Math.min(outer, FogEdge.tickingReach(simulationChunks));
		}
		inner = Math.max(Math.min(inner, outer - 2.0), config.minDistance());
		outer = Math.max(outer, inner + 2.0);
		return new double[] {inner, outer};
	}

	@Test
	void fogBandNeverCloserThanTheMinimum() {
		EntityConfig config = new EntityConfig();
		double min = config.minDistance();
		assertTrue(min == 12, "the minimum distance defaults to 12 (D-035): " + min);
		for (int chunks = 2; chunks <= 32; chunks++) {
			for (double dusk : new double[] {0.0, 0.5, 1.0}) {
				for (int sim : new int[] {0, 2, 6, 12}) {
					for (boolean close : new boolean[] {false, true}) {
						for (double reported : new double[] {Double.NaN, 6, 14, 20, 30, 55, 120, 400}) {
							FogEdge edge = edge(chunks, 32, sim, dusk, reported, close, config);
							String what = "chunks=" + chunks + " dusk=" + dusk + " sim=" + sim + " close=" + close + " reported=" + reported + " -> " + edge;
							assertTrue(edge.inner() >= min, "band starts closer than " + min + ": " + what);
							assertTrue(edge.outer() >= edge.inner() + 2.0 - 1.0E-6, "band thinner than 2 blocks: " + what);
							assertTrue(edge.limit() == (Double.isNaN(reported) ? edge.estimate() : reported) && edge.fromClient() == !Double.isNaN(reported),
									"the report does not decide the fog end: " + what);
							assertTrue(!edge.seeable() || edge.outer() <= edge.limit() - config.edgeMarginBlocks + 1.0E-6,
									"a seeable band reaches into the fog: " + what);
							assertTrue(edge.seeable() || edge.limit() - config.edgeMarginBlocks < min + 2.0 + 1.0E-6,
									"fog that leaves room past the minimum counted as too thick: " + what);
							assertTrue(edge.estimate() <= edge.renderLimit() + 1.0E-6, "dusk fog pushed the fog out: " + what);
							assertTrue(sim <= 0 || edge.outer() <= Math.max(FogEdge.tickingReach(sim), min + 2.0) + 1.0E-6,
									"band reaches the edge of the ticking range: " + what);
							assertTrue(!close || edge.outer() <= Math.max(config.closeMaxDistance, min + 2.0) + 1.0E-6, "close band too far: " + what);
						}
					}
				}
			}
		}
		// 12 chunks, no dusk fog, no report yet: 0.55 to 0.75 of the 192-block fog end.
		FogEdge vanilla = edge(12, 12, 0, 0.0, Double.NaN, false, config);
		assertTrue(near(vanilla.inner(), 0.55 * 192) && near(vanilla.outer(), 0.75 * 192) && !vanilla.fromClient(),
				"12 chunks should put him 106 to 144 blocks out: " + vanilla);
		FogEdge client = edge(6, 12, 0, 0.0, Double.NaN, false, config);
		assertTrue(client.chunks() == 6 && client.outer() <= 0.75 * 96 + 1.0E-6, "the client's smaller view distance wins: " + client);
		// The estimate (core's FogLimits) follows the dusk fog: half of it closes 192 in to sqrt(192 * 24), all of it to 24.
		FogEdge half = edge(12, 12, 0, 0.5, Double.NaN, false, config);
		assertTrue(near(half.limit(), Math.sqrt(192 * DUSK_MIN)) && half.outer() < half.limit(), "half dusk fog: " + half);
		FogEdge dusk = edge(12, 12, 0, 1.0, Double.NaN, false, config);
		assertTrue(near(dusk.limit(), DUSK_MIN) && near(dusk.inner(), 0.55 * DUSK_MIN) && dusk.seeable(), "full dusk fog: " + dusk);
		// The client's report wins over the estimate. Mariano's playtest: dusk fog 0.6 at dusk draws the fog end at
		// 192 * (24 / 192)^0.6, about 55 blocks; he stands 30 to 41 blocks out, the close one 19 to 28.
		double fogEnd = 192 * Math.pow(DUSK_MIN / 192, 0.6);
		FogEdge reported = edge(12, 12, 0, 0.0, fogEnd, false, config);
		assertTrue(reported.fromClient() && near(reported.limit(), fogEnd) && near(reported.inner(), 0.55 * fogEnd)
				&& near(reported.outer(), 0.75 * fogEnd), "the reported fog end is not used: " + reported);
		FogEdge reportedClose = edge(12, 12, 0, 0.0, fogEnd, true, config);
		assertTrue(near(reportedClose.inner(), 0.35 * fogEnd) && near(reportedClose.outer(), 0.50 * fogEnd), "close in dusk fog: " + reportedClose);
		// Fog so thick (a surge, blindness, under water) that 12 blocks out is past it: no sighting can be seen.
		assertFalse(edge(12, 12, 0, 0.0, 14.0, false, config).seeable(), "a sighting in 14-block fog");
	}

	@Test
	void closeBandIsAShareOfTheFogClampedToItsBlocks() {
		EntityConfig config = new EntityConfig();
		assertTrue(config.closeFractionMin == 0.35 && config.closeFractionMax == 0.50 && config.closeMinDistance == 16
				&& config.closeMaxDistance == 28 && config.normalFractionMin == 0.55 && config.normalFractionMax == 0.75, "D-035 defaults");
		// Inside the clamp: plain shares of the fog end.
		double[] mid = FogEdge.band(55.0, true, 0, config);
		assertTrue(near(mid[0], 0.35 * 55) && near(mid[1], 0.50 * 55), "55-block fog: " + mid[0] + ".." + mid[1]);
		// Clear weather: both shares past 28, so the band is the clamp's last 2 blocks.
		double[] clear = FogEdge.band(192.0, true, 0, config);
		assertTrue(near(clear[0], 26) && near(clear[1], 28), "clear: " + clear[0] + ".." + clear[1]);
		// Thick fog: both shares under 16, so the band is the clamp's first 2 blocks.
		double[] thick = FogEdge.band(30.0, true, 0, config);
		assertTrue(near(thick[0], 16) && near(thick[1], 18), "30-block fog: " + thick[0] + ".." + thick[1]);
		// Thicker still: the margin inside the fog end pulls it in, the minimum distance holds.
		double[] thicker = FogEdge.band(18.0, true, 0, config);
		assertTrue(near(thicker[0], 14) && near(thicker[1], 16), "18-block fog: " + thicker[0] + ".." + thicker[1]);
		// The normal band never takes the clamp.
		double[] normal = FogEdge.band(55.0, false, 0, config);
		assertTrue(near(normal[0], 0.55 * 55) && near(normal[1], 0.75 * 55), "normal: " + normal[0] + ".." + normal[1]);
		// Everything follows the tunables, swapped ends included.
		config.closeFractionMin = 0.4;
		config.closeFractionMax = 0.25;
		config.closeMinDistance = 22;
		config.closeMaxDistance = 12;
		double[] tuned = FogEdge.band(55.0, true, 0, config);
		assertTrue(near(tuned[0], 0.25 * 55) && near(tuned[1], 22), "tuned: " + tuned[0] + ".." + tuned[1]);
		// minDistance never goes under 8, whatever the file says.
		config.minDistance = 4;
		assertTrue(config.minDistance() == EntityConfig.MIN_DISTANCE_FLOOR, "minDistance under 8: " + config.minDistance());
		config.minDistance = Double.NaN;
		assertTrue(config.minDistance() == EntityConfig.MIN_DISTANCE_FLOOR, "a NaN minDistance");
		config.minDistance = 20;
		double[] far = FogEdge.band(55.0, true, 0, config);
		assertTrue(far[0] >= 20, "a tuned minDistance is not held: " + far[0]);
	}

	@Test
	void approachCountsOnlyRealApproaches() {
		EntityConfig config = new EntityConfig();
		double step = config.approachStepBlocks;
		// One block forward, the bug that sent him running: nothing.
		Approach one = new Approach();
		one.update(30.0, step);
		assertTrue(one.update(29.0, step) == 0.0, "a single step counted");
		// Shuffling forward and back for a long time: nothing.
		Approach shuffle = new Approach();
		for (int i = 0; i < 200; i++) {
			shuffle.update(i % 2 == 0 ? 30.0 : 29.0, step);
		}
		assertTrue(shuffle.closed() == 0.0, "shuffling counted " + shuffle.closed());
		// Strafing in a straight line past him at 30 blocks: the distance only grows.
		Approach strafe = new Approach();
		for (int i = 0; i <= 100; i++) {
			strafe.update(Math.hypot(30.0, i * 0.2), step);
		}
		assertTrue(strafe.closed() == 0.0, "strafing counted " + strafe.closed());
		// Walking straight at him, 0.2 blocks a tick: counts, and reaches 10 blocks after about 10 blocks.
		Approach walk = new Approach();
		double d = 40.0;
		walk.update(d, step);
		int ticks = 0;
		while (walk.update(d -= 0.2, step) < config.approachBlocks && ticks < 1000) {
			ticks++;
		}
		assertTrue(walk.closed() >= config.approachBlocks && 40.0 - d <= config.approachBlocks + step + 1.0E-6, "walking in: " + (40.0 - d));
		// Walk in 6, back off 6, walk in 6 again: 12 closed, both walks count.
		Approach twice = new Approach();
		for (double x : new double[] {40, 37, 34, 37, 40, 37, 34}) {
			twice.update(x, step);
		}
		assertTrue(Math.abs(twice.closed() - 12.0) < 1.0E-6, "in, back, in again: " + twice.closed());
	}

	@Test
	void nothingButFleeEndsASightingBeforeMinSeen() {
		long minSeen = 60;
		// Never seen: only the flee distance ends it.
		assertTrue(SightingRules.endCause(false, true, true, -1, minSeen) == SightingRules.EndCause.NONE, "ended unseen");
		assertTrue(SightingRules.endCause(true, false, false, -1, minSeen) == SightingRules.EndCause.FLEE, "no flee unseen");
		// Seen for less than minSeen: a finished stare or approach waits, the flee distance does not.
		assertTrue(SightingRules.endCause(false, true, true, minSeen - 1, minSeen) == SightingRules.EndCause.NONE, "ended before minSeen");
		assertTrue(SightingRules.endCause(true, true, true, 0, minSeen) == SightingRules.EndCause.FLEE, "flee waited for minSeen");
		// From minSeen on: the stare first, then the approach.
		assertTrue(SightingRules.endCause(false, true, true, minSeen, minSeen) == SightingRules.EndCause.STARE, "stare at minSeen");
		assertTrue(SightingRules.endCause(false, false, true, minSeen + 5, minSeen) == SightingRules.EndCause.APPROACH, "approach after minSeen");
		assertTrue(SightingRules.endCause(false, false, false, minSeen + 5, minSeen) == SightingRules.EndCause.NONE, "ended for nothing");
		// The out-of-view removals wait for minSeen too, unless he fled.
		assertFalse(SightingRules.mayEndOutOfView(true, minSeen - 1, minSeen, false), "removed out of view before minSeen");
		assertTrue(SightingRules.mayEndOutOfView(true, minSeen - 1, minSeen, true), "kept after fleeing");
		assertTrue(SightingRules.mayEndOutOfView(true, minSeen, minSeen, false) && SightingRules.mayEndOutOfView(false, -1, minSeen, false),
				"kept after minSeen, or never seen");
	}

	@Test
	void threeHundredBlocksFromTheLastSighting() {
		Mc.boot();
		int spacing = ModConfig.pacing().sightingMinSpacing;
		EntityData data = new EntityData();
		assertTrue(data.farEnough(GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), spacing), "no sighting yet, yet too close");
		data.recordSighting("ridge", GlobalPos.of(Level.OVERWORLD, new BlockPos(100, 70, 100)), 3);
		assertFalse(data.farEnough(GlobalPos.of(Level.OVERWORLD, new BlockPos(100 + spacing - 1, 64, 100)), spacing), "299 blocks away allowed");
		assertFalse(data.farEnough(GlobalPos.of(Level.OVERWORLD, new BlockPos(300, 64, 300)), spacing), "283 blocks (diagonal) allowed");
		assertTrue(data.farEnough(GlobalPos.of(Level.OVERWORLD, new BlockPos(100 + spacing, 64, 100)), spacing), "300 blocks away refused");
		assertTrue(data.farEnough(GlobalPos.of(Level.NETHER, new BlockPos(100, 64, 100)), spacing), "another dimension refused");
		data.recordFake(GlobalPos.of(Level.OVERWORLD, new BlockPos(1000, 64, 1000)), 9);
		assertFalse(data.farEnough(GlobalPos.of(Level.OVERWORLD, new BlockPos(1100, 64, 1000)), spacing), "a fake does not count for the place");
	}

	@Test
	void neverTheSameVariantTwiceInARow() {
		Mc.boot();
		EntityData data = new EntityData();
		assertTrue(data.variantAllows(Variant.COW), "first sighting refused");
		data.recordSighting(Variant.COW.shortName(), GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), 1);
		assertFalse(data.variantAllows(Variant.COW), "the cow twice in a row");
		assertTrue(data.variantAllows(Variant.RIDGE), "another variant refused");
		data.recordFake(GlobalPos.of(Level.OVERWORLD, new BlockPos(900, 64, 0)), 2);
		assertFalse(data.variantAllows(Variant.COW), "a fake reset the variant rule");
		data.recordSighting(Variant.RIDGE.shortName(), GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), 3);
		assertTrue(data.variantAllows(Variant.COW) && !data.variantAllows(Variant.RIDGE), "the rule follows the last variant");
	}

	@Test
	void neverTwoInOneInGameDay() {
		Mc.boot();
		int max = ModConfig.pacing().sightingsPerDayMax;
		EntityData data = new EntityData();
		assertTrue(data.dayAllows(5, max), "nothing yet, refused");
		data.recordSighting("cow", GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), 5);
		assertFalse(data.dayAllows(5, max), "two on day 5");
		assertTrue(data.dayAllows(6, max), "day 6 refused");
		data.recordFake(GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), 6);
		assertFalse(data.dayAllows(6, max), "a fake then a sighting on the same day");
		assertTrue(SightingRules.dayAllows(7, 1, 7, 2) && !SightingRules.dayAllows(7, 2, 7, 2), "the per-day maximum");
	}

	@Test
	void timeOfDayGates() {
		EntityConfig config = new EntityConfig();
		assertTrue(SightingRules.clearDaylight(6000, false, config), "noon counts as dusk");
		assertFalse(SightingRules.clearDaylight(6000, true, config), "rain at noon is clear daylight");
		assertFalse(SightingRules.clearDaylight(12500, false, config), "dusk is clear daylight");
		assertFalse(SightingRules.clearDaylight(18000, false, config), "midnight is clear daylight");
		assertTrue(SightingRules.duskSky(12500, false, config) && SightingRules.duskSky(23000, false, config), "dusk and dawn skies");
		assertFalse(SightingRules.duskSky(18000, false, config), "midnight is a dusk sky");
		assertTrue(SightingRules.night(18000, config) && !SightingRules.night(12000, config), "night window");
		assertTrue(SightingRules.inWindow(500, 23000, 1000) && !SightingRules.inWindow(5000, 23000, 1000), "windows past midnight");
	}

	@Test
	void recordSurvivesSaving() {
		Mc.boot();
		EntityData data = new EntityData();
		data.recordSighting("ridge", GlobalPos.of(Level.OVERWORLD, new BlockPos(5, 70, -9)), 4);
		data.recordFake(GlobalPos.of(Level.OVERWORLD, new BlockPos(500, 70, -9)), 4);
		data.recordStared();
		Tag encoded = EntityData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		EntityData decoded = EntityData.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
		assertTrue(decoded.lastVariant().equals("ridge") && decoded.lastDay() == 4 && decoded.countOnLastDay() == 2
				&& decoded.sightings() == 1 && decoded.fakes() == 1 && decoded.stared() == 1
				&& decoded.lastPos() != null && decoded.lastPos().pos().equals(new BlockPos(500, 70, -9)), "record lost on save: " + encoded);
	}

	@Test
	void viewBoxCoversTheModelInEveryPose() {
		Mc.boot();
		Vec3 feet = new Vec3(10.5, 64.0, -3.5);
		AABB box = HimEntity.viewBox(feet);
		// Model extremes in blocks (player scale 0.9375, outer layers included), facing south: standing shoulders and
		// sleeves, swinging hands, the hat; low on all fours the legs 0.74 behind and the head 0.38 in front.
		double[][] extremes = {
				{0.49, 1.40, 0.0}, {-0.49, 1.40, 0.0}, {0.40, 0.90, 0.50}, {0.0, 1.91, 0.0}, {0.27, 1.91, 0.27},
				{0.25, 0.0, 0.74}, {-0.25, 0.72, 0.74}, {0.50, 0.0, 0.10}, {0.28, 1.13, -0.38}, {-0.28, 0.65, -0.38}};
		for (int yaw = 0; yaw < 360; yaw += 5) {
			double r = Math.toRadians(yaw);
			for (double[] p : extremes) {
				Vec3 rotated = new Vec3(p[0] * Math.cos(r) - p[2] * Math.sin(r), p[1], p[0] * Math.sin(r) + p[2] * Math.cos(r));
				assertTrue(box.deflate(0.05).contains(feet.add(rotated)), "the view box misses " + rotated + " at yaw " + yaw);
			}
		}
	}

	@Test
	void spawnAtKeepsTheMinimumDistance() {
		Mc.boot();
		double min = EntityConfig.get().minDistance();
		Vec3 feet = new Vec3(0.5, 64.0, 0.5);
		AABB box = HimEntity.viewBox(feet);
		assertTrue(FigureApi.tooClose(List.of(new Vec3(0.5, 65.6, min - 0.5)), box, min), "a player just inside the minimum distance is not too close");
		assertTrue(FigureApi.tooClose(List.of(new Vec3(100, 65, 100), new Vec3(min, 65.6, 0.5)), box, min),
				"one far player hides a near one");
		assertFalse(FigureApi.tooClose(List.of(new Vec3(0.5, 65.6, min + 1.5)), box, min), "a player just past the minimum distance is too close");
		assertFalse(FigureApi.tooClose(List.of(), box, min), "nobody is too close");
	}

	/**
	 * Between trunks stands 18 to 40 blocks out whatever the fog end, never past the fog end's margin, the ticking range
	 * or the minimum distance: in clear daylight at 16 chunks the normal band put him 140 to 190 blocks out, where half a
	 * figure behind a tree is a few pixels.
	 */
	@Test
	void theTrunkBandStaysInItsBlocksInsideTheFog() {
		EntityConfig config = new EntityConfig();
		assertTrue(config.trunkMinDistance == 18 && config.trunkMaxDistance == 40, "trunk band defaults " + config.trunkMinDistance + ".."
				+ config.trunkMaxDistance);
		assertTrue(FogEdge.Kind.of(Variant.BETWEEN_TRUNKS) == FogEdge.Kind.TRUNK, "between trunks does not take the trunk band");
		double margin = config.edgeMarginBlocks;
		double min = config.minDistance();
		for (int sim : new int[] {0, 4, 5, 6, 8, 12, 32}) {
			double ticking = sim > 0 ? FogEdge.tickingReach(sim) : Double.MAX_VALUE;
			for (double limit = 6.0; limit <= 400.0; limit += 0.5) {
				double[] band = FogEdge.band(limit, FogEdge.Kind.TRUNK, sim, config);
				String what = "limit=" + limit + " sim=" + sim + " -> " + band[0] + ".." + band[1];
				double room = Math.min(Math.min(limit - margin, config.maxSpawnDistance), ticking);
				assertTrue(band[0] >= min - 1.0E-6 && band[1] >= band[0] + 2.0 - 1.0E-6, "under the minimum or thinner than 2 blocks: " + what);
				assertTrue(band[1] <= 40.0 + 1.0E-6 || band[1] <= min + 2.0 + 1.0E-6, "past 40 blocks: " + what);
				assertTrue(band[1] <= room + 1.0E-6 || room < min + 2.0, "past the fog end's margin or the ticking range: " + what);
				if (room >= 20.0) {
					assertTrue(near(band[0], 18.0) && near(band[1], Math.min(40.0, room)), "not 18 to 40 where the fog leaves room: " + what);
				}
			}
		}
		// The live path: clear daylight at 16 chunks, no report. The normal band is far out; the trunk band is 18 to 40.
		FogEdge normal = edge(16, 16, 0, 0.0, Double.NaN, FogEdge.Kind.NORMAL, config);
		FogEdge trunk = edge(16, 16, 0, 0.0, Double.NaN, FogEdge.Kind.TRUNK, config);
		assertTrue(normal.inner() > 100.0, "the normal band is not the far one the playtest saw: " + normal);
		assertTrue(near(trunk.inner(), 18.0) && near(trunk.outer(), 40.0) && trunk.seeable(), "clear daylight trunk band: " + trunk);
		// Dusk fog 0.6 (a 55-block fog end): still 18 to 40. A 30-block fog end: 18 to 28, inside its margin.
		double fogEnd = 192 * Math.pow(DUSK_MIN / 192, 0.6);
		FogEdge dusk = edge(12, 12, 0, 0.0, fogEnd, FogEdge.Kind.TRUNK, config);
		assertTrue(near(dusk.inner(), 18.0) && near(dusk.outer(), 40.0) && dusk.seeable(), "dusk trunk band: " + dusk);
		FogEdge thick = edge(12, 12, 0, 0.0, 30.0, FogEdge.Kind.TRUNK, config);
		assertTrue(near(thick.inner(), 18.0) && near(thick.outer(), 28.0) && thick.seeable(), "30-block fog trunk band: " + thick);
		assertFalse(edge(12, 12, 0, 0.0, 14.0, FogEdge.Kind.TRUNK, config).seeable(), "a trunk sighting in 14-block fog");
		// Tunable, swapped ends included; NaN in the file falls back to 18 and 40.
		config.trunkMinDistance = 30;
		config.trunkMaxDistance = 22;
		double[] tuned = FogEdge.band(192.0, FogEdge.Kind.TRUNK, 0, config);
		assertTrue(near(tuned[0], 22.0) && near(tuned[1], 30.0), "tuned: " + tuned[0] + ".." + tuned[1]);
		config.trunkMinDistance = Double.NaN;
		config.trunkMaxDistance = Double.NaN;
		double[] fallback = FogEdge.band(192.0, FogEdge.Kind.TRUNK, 0, config);
		assertTrue(near(fallback[0], 18.0) && near(fallback[1], 40.0), "NaN: " + fallback[0] + ".." + fallback[1]);
	}

	/** Every variant but between trunks keeps the band it had before the trunk fix, whatever the trunk band is set to. */
	@Test
	void everyOtherVariantKeepsItsBand() {
		EntityConfig tuned = new EntityConfig();
		tuned.closeFractionMin = 0.4;
		tuned.closeFractionMax = 0.25;
		tuned.closeMinDistance = 22;
		tuned.closeMaxDistance = 12;
		tuned.normalFractionMin = 0.6;
		tuned.trunkMinDistance = 9;
		tuned.trunkMaxDistance = 90;
		for (EntityConfig config : List.of(new EntityConfig(), tuned)) {
			for (Variant variant : Variant.values()) {
				if (variant == Variant.BETWEEN_TRUNKS) {
					continue;
				}
				boolean close = variant == Variant.CLOSE;
				assertTrue(FogEdge.Kind.of(variant) == (close ? FogEdge.Kind.CLOSE : FogEdge.Kind.NORMAL), variant + " changed its band kind");
				for (int sim : new int[] {0, 3, 6, 12}) {
					for (double limit = 6.0; limit <= 400.0; limit += 0.5) {
						double[] before = bandBeforeTheTrunkFix(limit, close, sim, config);
						double[] now = FogEdge.band(limit, FogEdge.Kind.of(variant), sim, config);
						double[] flag = FogEdge.band(limit, close, sim, config);
						assertTrue(near(before[0], now[0]) && near(before[1], now[1]) && near(flag[0], now[0]) && near(flag[1], now[1]),
								variant + " at fog end " + limit + " sim " + sim + ": " + before[0] + ".." + before[1] + " became " + now[0] + ".." + now[1]);
					}
				}
			}
		}
		FogEdge byVariant = edge(12, 12, 6, 0.5, Double.NaN, FogEdge.Kind.of(Variant.WALKS_AWAY), new EntityConfig());
		FogEdge byFlag = edge(12, 12, 6, 0.5, Double.NaN, false, new EntityConfig());
		assertTrue(byVariant.equals(byFlag), "the normal edge moved: " + byFlag + " -> " + byVariant);
	}

	/** A version 4 section (v1.2, v1.3) reads as version 5: the trunk band's fields at their defaults, every value set kept. */
	@Test
	void aVersion4EntitySectionUpgradesToVersion5() {
		JsonObject sections = JsonParser.parseString("{\"entity\": {\"version\": 4, \"closeMinDistance\": 20.0,"
				+ " \"normalFractionMax\": 0.7, \"glimpseMinDistance\": 16.0, \"screenshotMinPixels\": 30}}").getAsJsonObject();
		EntityConfig read = ModConfig.readSection(sections, "entity", EntityConfig.class, EntityConfig::new);
		EntityConfig defaults = new EntityConfig();
		assertTrue(EntityConfig.CURRENT_VERSION == 5 && read.version == 5, "version " + read.version);
		assertTrue(read.closeMinDistance == 20.0 && read.normalFractionMax == 0.7 && read.glimpseMinDistance == 16.0 && read.screenshotMinPixels == 30,
				"a value the player set was lost");
		assertTrue(read.trunkMinDistance == 18 && read.trunkMaxDistance == 40, "the trunk band's defaults are missing");
		assertTrue(read.closeMaxDistance == defaults.closeMaxDistance && read.normalFractionMin == defaults.normalFractionMin
				&& read.minDistance == defaults.minDistance, "a default moved");
		assertFalse(read.upgrade(), "upgraded twice");
	}
}

package com.forzacode.a1016_02.atmosphere;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.forzacode.a1016_02.atmosphere.sc2.s21.Cluster;
import com.forzacode.a1016_02.atmosphere.sc2.s21.Herds;
import com.forzacode.a1016_02.atmosphere.sc2.s21.Ring;
import com.forzacode.a1016_02.atmosphere.sc2.s21.Sc21Config;
import com.forzacode.a1016_02.atmosphere.sc2.s22.Line;
import com.forzacode.a1016_02.atmosphere.sc2.s23.HeldBreath;
import com.forzacode.a1016_02.atmosphere.sc2.s24.Trail;
import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Remains;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreated2InstrumentTests} (no world needed). */
class SelfCreated2InstrumentTestsUnit {
	/**
	 * The radius is the count times the spacing over 2 pi, clamped 4 to 9 (R11-10); the slots go round widdershins (a falling
	 * angle, counter-clockwise seen from above), the point ahead is ahead that way, an animal behind its slot walks faster;
	 * the cells of the way round are at most the cap and each is on the circle; the slots are handed out in the order the
	 * animals stand (nobody crosses).
	 */
	@Test
	void theRingsGeometryGoesWiddershinsWithItsRadiusClampedAndItsSlotsInOrder() {
		Mc.boot();
		assertTrue(Ring.radius(7, 2.2) == 4.0 && Ring.radius(40, 3.2) == 9.0, "the clamp");
		assertTrue(Math.abs(Ring.radius(14, 3.2) - 14 * 3.2 / (2 * Math.PI)) < 1.0E-9, "14 at 3.2: " + Ring.radius(14, 3.2));
		// R11-10: every cell of the widest ring is bared, one wide, at the default cap.
		List<BlockPos> widest = Ring.cells(new Vec3(0.5, 64, 0.5), Ring.MAX_RADIUS, 63, Integer.MAX_VALUE);
		assertTrue(widest.size() <= new Sc21Config().printCells, "the widest ring has " + widest.size() + " cells, the cap " + new Sc21Config().printCells);
		Sc21Config old = new Sc21Config();
		old.version = 1;
		old.spacing = 2.2;
		old.printCells = 48;
		old.upgrade();
		assertTrue(old.version == Sc21Config.VERSION && old.spacing == 3.2 && old.printCells == 72, "version 1's defaults become 2's");
		assertTrue(Ring.turn(5.0, 10) < 0 && Ring.ahead(1.0, 0.3) < 1.0, "not widdershins (a falling angle)");
		// East (angle 0) to north (-pi/2) is counter-clockwise seen from above with north up.
		Vec3 middle = new Vec3(0.5, 64, 0.5);
		Vec3 east = Ring.at(middle, 5, 0, 64);
		Vec3 next = Ring.at(middle, 5, Ring.ahead(0, 0.5), 64);
		assertTrue(east.x > middle.x && next.z < middle.z, "from the east the way round goes north: " + next);
		double slot = 0.8;
		Vec3 ahead = Ring.pointAhead(middle, 5, slot, 64);
		assertTrue(Ring.angleOf(middle, ahead) < slot && Math.abs(Ring.diff(Ring.angleOf(middle, ahead), slot)) >= Math.toRadians(24.9),
				"the point ahead: " + Ring.angleOf(middle, ahead));
		assertTrue(Ring.behindBy(5, 1.0, 0.8) > 0 && Ring.behindBy(5, 0.6, 0.8) < 0, "behind and ahead of the slot");
		assertTrue(Ring.wantedSpeed(1.0) > Ring.SLOT_SPEED && Ring.wantedSpeed(-1.0) < Ring.SLOT_SPEED, "the keeping speed");
		assertTrue(Ring.factorFor(0.08, 0.23) > 0.3 && Ring.factorFor(0.08, 0.23) < 1.2, "a walk, never a run: " + Ring.factorFor(0.08, 0.23));
		List<BlockPos> cells = Ring.cells(middle, 7.0, 63, 48);
		assertTrue(cells.size() <= 48 && cells.size() >= 30, "cells: " + cells.size());
		for (BlockPos cell : cells) {
			double d = Math.sqrt(Herds.flatSqr(Vec3.atCenterOf(cell), middle));
			assertTrue(Math.abs(d - 7.0) <= 1.0, "a cell off the way round: " + cell.toShortString() + " at " + d);
		}
		double[] angles = {0.1, 2.0, -1.5, 3.0, -2.6};
		int[] slots = Ring.assign(angles, 0.1);
		assertTrue(java.util.Arrays.stream(slots).sorted().boxed().toList().equals(List.of(0, 1, 2, 3, 4)), "not one slot each: "
				+ java.util.Arrays.toString(slots));
		for (int i = 0; i < angles.length; i++) {
			assertTrue(Math.abs(Ring.diff(angles[i], Ring.slot(0.1, slots[i], 5))) <= Math.PI * 2 / 5, "animal " + i + " walks past others");
		}
	}

	/** The herd: 7 of one kind round a point 24 to 64 off; 6 is too few, two kinds of 4 are not one herd, too near or too far is none. */
	@Test
	void aHerdFitsOnlyWithEnoughOfOneKindInTheBand() {
		Mc.boot();
		Vec3 target = new Vec3(0, 64, 0);
		assertTrue(Cluster.find(herd("sheep", 7, 40, 0), target, 7, 14, 24, 64, 24).isPresent(), "7 sheep 40 off");
		assertTrue(Cluster.find(herd("sheep", 6, 40, 0), target, 7, 14, 24, 64, 24).isEmpty(), "6 sheep");
		List<Cluster.Candidate<Integer>> mixed = new ArrayList<>(herd("sheep", 4, 40, 0));
		mixed.addAll(herd("cow", 4, 40, 1));
		assertTrue(Cluster.find(mixed, target, 7, 14, 24, 64, 24).isEmpty(), "4 sheep and 4 cows");
		assertTrue(Cluster.find(herd("sheep", 9, 10, 0), target, 7, 14, 24, 64, 24).isEmpty(), "9 sheep 10 off");
		assertTrue(Cluster.find(herd("sheep", 9, 80, 0), target, 7, 14, 24, 64, 24).isEmpty(), "9 sheep 80 off");
		Optional<Cluster<Integer>> big = Cluster.find(herd("sheep", 20, 40, 0), target, 7, 14, 24, 64, 24);
		assertTrue(big.isPresent() && big.get().members().size() == 14, "at most 14: " + big.map(c -> c.members().size()));
	}

	/** Every card's tier, stage, tags, habits and fake are the pacing table's (docs/SELF_CREATED_2.md, "Pacing"). */
	@Test
	void theFourCardsHaveThePacingTablesShapes() {
		Mc.mod();
		shape("sc_21", Tier.MINOR, Stage.TRACES, Set.of(CardTag.MOB), Set.of(Habit.WATCHER, Habit.VISITOR), true);
		shape("sc_22", Tier.MINOR, Stage.TRACES, Set.of(CardTag.MOB), Set.of(Habit.WATCHER, Habit.MOURNER), false);
		shape("sc_23", Tier.MINOR, Stage.PROXIMITY, Set.of(CardTag.MOB), Set.of(Habit.WATCHER), true);
		shape("sc_24", Tier.AMBIENT, Stage.TRACES, Set.of(CardTag.MOB, CardTag.UNSHARED), Set.of(Habit.WATCHER, Habit.VISITOR), false);
	}

	/** The way ends at the place, passes the target at its distance, and starts 48 to 64 from them on the far side. */
	@Test
	void theFilesWayPassesTheTargetAtItsDistanceFromTheFarSide() {
		Mc.boot();
		Vec3 target = new Vec3(100, 64, -40);
		Vec3 place = new Vec3(-250, 64, 160);
		for (int side : new int[] {1, -1}) {
			for (double pass : new double[] {24, 32, 40}) {
				Line line = Line.of(target, place, pass, 56, side).orElseThrow();
				assertTrue(Math.abs(line.across(target) - pass) < 1.0E-6, "passes at " + line.across(target) + ", not " + pass);
				double start = Math.sqrt(Herds.flatSqr(line.start(), target));
				assertTrue(Math.abs(start - 56) < 1.0E-6, "starts " + start + " off");
				assertTrue(Herds.flatSqr(line.start(), place) > Herds.flatSqr(target, place), "the start is not on the far side");
				Vec3 toPlace = place.subtract(line.start()).normalize();
				assertTrue(toPlace.x * line.dir().x + toPlace.z * line.dir().z > 0.9999, "it does not head for the place");
				assertTrue(line.along(target) > 0 && line.along(target) < line.length(), "it does not pass the target on the way");
			}
		}
		assertTrue(Line.of(target, target.add(30, 0, 0), 30, 56, 1).isEmpty(), "a place nearer than the start");
		List<Vec3> file = Line.of(target, place, 30, 56, 1).orElseThrow().file(5, 2.0);
		assertTrue(Math.abs(file.get(1).distanceTo(file.get(0)) - 2.0) < 1.0E-6, "the file's spacing");
	}

	/** The bearing: his place if one is known, else where he last stood, else the origin; one under 4 off is passed over. */
	@Test
	void theHeldBreathsBearingIsHisPlaceThenWhereHeStoodThenTheOrigin() {
		Mc.boot();
		Vec3 from = new Vec3(500, 70, 500);
		Remains.Place place = new Remains.Place(Remains.Kind.HOLLOW, Level.OVERWORLD, new BoundingBox(900, 60, 900, 960, 120, 960), new BlockPos(930, 70, 930),
				new BlockPos(900, 70, 930), Direction.WEST, Optional.empty(), 0L, 0);
		Vec3 stood = new Vec3(100, 70, 800);
		assertTrue(HeldBreath.bearing(Optional.of(place), Optional.of(stood), from).from() == HeldBreath.From.PLACE, "the place first");
		assertTrue(HeldBreath.bearing(Optional.empty(), Optional.of(stood), from).toward().equals(stood), "then where he stood");
		HeldBreath.Bearing origin = HeldBreath.bearing(Optional.empty(), Optional.empty(), from);
		assertTrue(origin.from() == HeldBreath.From.ORIGIN && Math.abs(origin.toward().x) < 1 && Math.abs(origin.toward().z) < 1, "then the origin");
		assertTrue(HeldBreath.bearing(Optional.empty(), Optional.of(from.add(1, 0, 1)), from).from() == HeldBreath.From.ORIGIN, "a spot underfoot");
		Vec3 point = HeldBreath.facePoint(new Vec3(0, 65, 0), new Vec3(30, 0, 40), 200);
		// R11-11: 80 over the eyes, so every head tilts up at once (about 22 degrees).
		assertTrue(Math.abs(point.x - 120) < 1.0E-6 && Math.abs(point.z - 160) < 1.0E-6 && point.y == 65 + HeldBreath.LOOK_UP,
				"200 along it, looking up: " + point);
		double pitch = Math.toDegrees(Math.atan2(HeldBreath.LOOK_UP, 200.0));
		assertTrue(pitch >= 15.0 && pitch <= 30.0, "the heads tilt " + pitch);
	}

	/** The way back along a trail: by length of way, from where they are now, the oldest point past its end. */
	@Test
	void theTrailWalksBackByLengthOfWay() {
		Mc.boot();
		Trail trail = new Trail();
		for (int i = 0; i <= 20; i++) {
			trail.add(new Vec3(i, 64, 0), true);
		}
		for (int i = 1; i <= 10; i++) {
			trail.add(new Vec3(20, 64, i), i < 4);
		}
		Vec3 back = trail.back(new Vec3(20, 64, 10), 15).orElseThrow();
		assertTrue(back.distanceTo(new Vec3(15, 64, 0)) < 1.0E-6, "15 back is " + back);
		assertTrue(trail.back(new Vec3(20, 64, 10), 500).orElseThrow().equals(new Vec3(0, 64, 0)), "past its end");
		Trail.Point[] mouth = trail.mouth().orElseThrow();
		assertTrue(mouth[0].pos().equals(new Vec3(20, 64, 3)) && mouth[1].pos().equals(new Vec3(20, 64, 4)), "the mouth: " + mouth[0].pos());
	}

	private static List<Cluster.Candidate<Integer>> herd(String kind, int n, double off, int salt) {
		List<Cluster.Candidate<Integer>> list = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			double a = i * 2.4 + salt;
			list.add(new Cluster.Candidate<>(i, kind, new Vec3(off + Math.cos(a) * 3, 64, Math.sin(a) * 3)));
		}
		return list;
	}

	private static void shape(String id, Tier tier, Stage stage, Set<CardTag> tags, Set<Habit> habits, boolean fake) {
		Optional<EventCard> card = CardRegistry.get(id);
		assertTrue(card.isPresent(), id + " is not registered");
		EventCard c = card.get();
		assertTrue(c.tier() == tier && c.earliestStage() == stage && c.tags().equals(tags) && c.habits().equals(habits) && c.hasFake() == fake,
				id + ": " + c.tier() + " " + c.earliestStage() + " " + c.tags() + " " + c.habits() + " fake " + c.hasFake());
		// A shared moment is neither PERSONAL nor UNSHARED (D-060): the director makes every sharer feel it.
		assertFalse(c.tags().contains(CardTag.PERSONAL), id + " is PERSONAL");
	}
}

package com.forzacode.a1016_02.world;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static com.forzacode.a1016_02.world.SelfCreatedWorldTests.*;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc.Tracks;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedWorldTests} (no world needed). */
class SelfCreatedWorldTestsUnit {
	/** The line itself: straight for the last cells before the door, then a wander of one block at most every 4. */
	@Test
	void tracksLineWandersOneBlockEveryFourAndPrintsAlternate() {
		BlockPos outside = new BlockPos(100, 64, 100);
		for (int seed = 0; seed < 20; seed++) {
			List<BlockPos> line = Tracks.line(outside, 270.0F, 24, RandomSource.create(seed));
			assertTrue(line.getFirst().equals(outside), "the line does not start at the door");
			for (int t = 1; t < line.size(); t++) {
				int dz = line.get(t).getZ() - line.get(t - 1).getZ();
				assertTrue(line.get(t).getX() == outside.getX() + t, "not straight out east");
				assertTrue(dz == 0 || t % Tracks.WANDER_EVERY == 0 && Math.abs(dz) == 1, "a wander off the beat at " + t + ": " + dz);
				assertTrue(t >= Tracks.WANDER_EVERY || dz == 0, "a wander near the door");
			}
			List<BlockPos> steps = Tracks.steps(line, 270.0F, 2);
			for (int k = 0; k < steps.size(); k++) {
				BlockPos on = line.get(k * 2);
				assertTrue(steps.get(k).equals(k % 2 == 0 ? on : on.south()), "print " + k + " does not alternate");
			}
		}
		List<BlockPos> curve = Tracks.curve(outside, 3.0, 0.0, 5);
		BlockPos a = curve.getFirst();
		BlockPos b = curve.get(curve.size() / 2);
		BlockPos c = curve.getLast();
		long cross = (long) (b.getX() - a.getX()) * (c.getZ() - a.getZ()) - (long) (b.getZ() - a.getZ()) * (c.getX() - a.getX());
		assertTrue(curve.size() >= 3 && cross != 0, "the fake's prints are not a curve: " + curve);
	}

	/** The three cards are registered as the design's table says. */
	@Test
	void theCardsAreRegisteredAsTheTableSays() {
		Mc.mod();
		check("sc_08", Tier.MINOR, Stage.TRACES, Set.of(CardTag.SCAR), Set.of(Habit.VISITOR, Habit.COLLECTOR), false);
		check("sc_09", Tier.MINOR, Stage.TRACES, Set.of(CardTag.SCAR), Set.of(Habit.VISITOR, Habit.WATCHER), true);
		check("sc_11", Tier.MINOR, Stage.TRACES, Set.of(CardTag.LIGHT, CardTag.SCAR), Set.of(Habit.MOURNER, Habit.CARVER), false);
	}

	private static void check(String id, Tier tier, Stage stage, Set<CardTag> tags, Set<Habit> habits, boolean fake) {
		Optional<EventCard> card = CardRegistry.get(id);
		assertTrue(card.isPresent(), id + " is not registered");
		EventCard c = card.get();
		assertTrue(c.tier() == tier && c.earliestStage() == stage && c.tags().equals(tags) && c.habits().equals(habits) && c.hasFake() == fake, id + " is not as the table says");
	}
}

package com.forzacode.a1016_02.world;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc2.s28.Moves;
import com.forzacode.a1016_02.world.sc2.s28.S28Card;
import com.forzacode.a1016_02.world.sc2.s28.S28Data;
import com.forzacode.a1016_02.world.sc2.s28.Sc28Config;
import java.util.List;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import org.junit.jupiter.api.Test;
import static com.forzacode.a1016_02.world.SelfCreated2BorrowedTests.*;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Unit tests moved down from {@link SelfCreated2BorrowedTests} (no world needed). */
class SelfCreated2BorrowedTestsUnit {
	/** The card is the design's row, registered; the numbers are the plan's. */
	@Test
	void theCardAndItsNumbersAreThePlans() {
		Mc.mod();
		EventCard card = CardRegistry.get(Moves.ID).orElseThrow();
		assertTrue(card.tier() == Tier.MINOR && card.earliestStage() == Stage.TRACES && card.tags().equals(java.util.Set.of(CardTag.ITEM))
				&& card.habits().equals(java.util.Set.of(Habit.COLLECTOR, Habit.VISITOR)) && card.hasFake(), "sc_28 is not the plan's row");
		Sc28Config c = new Sc28Config();
		assertTrue(c.visitDays == 2 && c.visitRadius == 16 && c.nobodyWithin == 16 && c.awayDistance == 32 && c.maxPerWorld == 3
				&& c.minDaysApart == 3 && c.maxCount == 64, "the plan's numbers");
	}
	/** The saved data round trip and leniency; the card's kept answer is forgotten after a fire. */
	@Test
	void theDataSavesAndReadsLeniently() {
		S28Data data = new S28Data();
		UUID a = UUID.randomUUID();
		UUID b = UUID.randomUUID();
		data.visit(b, a, 12345L);
		data.moved(a, b, 7, false);
		data.moved(b, a, 9, true);
		CompoundTag tag = (CompoundTag) S28Data.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		S28Data read = S28Data.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(read.lastVisit(b, a) == 12345L && read.count() == 2 && read.lastDay() == 9 && a.equals(read.lastFrom()) && b.equals(read.lastTo()),
				"the round trip");
		CompoundTag broken = tag.copy();
		broken.putString("from", "not a uuid");
		broken.putString("count", "x");
		S28Data lenient = S28Data.CODEC.parse(NbtOps.INSTANCE, broken).getOrThrow();
		assertTrue(lenient.lastFrom() == null && lenient.count() == 0 && lenient.lastVisit(b, a) == 12345L, "not lenient");
		assertTrue(S28Data.CODEC.parse(NbtOps.INSTANCE, new CompoundTag()).getOrThrow().count() == 0, "an empty file");
		S28Card card = new S28Card();
		assertTrue(card.id().equals(Moves.ID) && !card.tags().contains(CardTag.PERSONAL) && !card.tags().contains(CardTag.UNSHARED), "the card's tags");
	}
	/** No host check: nothing of 28's code asks whether a player hosts (LAN host and guest alike). */
	@Test
	void nothingAsksWhoHosts() throws java.io.IOException {
		java.nio.file.Path root = sourceRoot();
		assertTrue(root != null, "no sources");
		for (String dir : List.of("com/forzacode/a1016_02/world/sc2/s28", "com/forzacode/a1016_02/atmosphere/sc2/s29", "com/forzacode/a1016_02/lore/sc2/s30")) {
			try (var files = java.nio.file.Files.walk(root.resolve(dir))) {
				for (java.nio.file.Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
					String text = java.nio.file.Files.readString(file);
					assertFalse(text.contains("isSingleplayerOwner") || text.contains("getSingleplayerProfile") || text.contains("isDedicatedServer")
							|| text.contains("isPublished"), file.getFileName() + " asks who hosts");
				}
			}
		}
	}}

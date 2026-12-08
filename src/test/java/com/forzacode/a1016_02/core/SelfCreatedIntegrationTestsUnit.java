package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.lore.sc.RecordRules;
import com.forzacode.a1016_02.testing.Mc;
import com.forzacode.a1016_02.world.sc.TorchTrail;
import com.forzacode.a1016_02.world.sc.Tracks;
import com.forzacode.a1016_02.world.sc.Turned;
import com.forzacode.a1016_02.world.sc.WhereHeStood;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedIntegrationTests} (no world needed). */
class SelfCreatedIntegrationTestsUnit {
	/** The block a conversion left round-trips under its own key; an entry saved without it (v1.3) loads with none. */
	@Test
	void theLedgerKeepsWhatAConversionLeftUnderAKeyOfItsOwn() {
		Mc.boot();
		var ops = Mc.nbtOps();
		TraceLedger.Entry entry = new TraceLedger.Entry(TraceLedger.Kind.CONVERT, "test:sc5/codec", 3, GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 2, 3)),
				Optional.empty(), Optional.of(SelfCreatedIntegrationTests.furnace(Direction.NORTH)), Optional.empty(), Optional.empty(), -1, -1, Optional.empty(),
				Optional.of(SelfCreatedIntegrationTests.furnace(Direction.EAST)));
		Tag tag = TraceLedger.Entry.CODEC.encodeStart(ops, entry).getOrThrow();
		assertTrue(tag instanceof net.minecraft.nbt.CompoundTag c && c.contains("after"), "no key of its own: " + tag);
		assertTrue(TraceLedger.Entry.CODEC.parse(ops, tag).getOrThrow().equals(entry), "the codec lost something");
		net.minecraft.nbt.CompoundTag v13 = ((net.minecraft.nbt.CompoundTag) tag).copy();
		v13.remove("after");
		assertTrue(TraceLedger.Entry.CODEC.parse(ops, v13).getOrThrow().after().isEmpty(), "an entry from before did not load");
		net.minecraft.nbt.CompoundTag broken = ((net.minecraft.nbt.CompoundTag) tag).copy();
		broken.putString("after", "not a block");
		assertTrue(TraceLedger.Entry.CODEC.parse(ops, broken).result().map(e -> e.after().isEmpty()).orElse(false), "a broken key broke the entry");
	}

	/** Every part of the layer put its revert in for the switch: core's and one per number, 01 to 15 (none run here). */
	@Test
	void everyNumberRegisteredItsRevert() {
		Mc.mod();
		List<String> ids = SelfCreated.registered().stream().map(java.util.Map.Entry::getKey).toList();
		assertTrue(ids.contains("core"), "core's revert: " + ids);
		for (int n = 1; n <= 15; n++) {
			String id = String.format(java.util.Locale.ROOT, "sc%02d", n);
			assertTrue(ids.contains(id), id + " has no revert: " + ids);
		}
	}

	/**
	 * 14 (d) counts his traces only: never an undo's own edits or their dependents (core's, the switch's give-backs),
	 * 08's turning back, Ending D's, what others left (t0rch's shaft), a give-back, the figure's dig or an accident's (a
	 * trap's taken block is its one clue; 15's is natural anyway); the layer's own traces count.
	 */
	@Test
	void theStatisticsCountHisTracesOnly() {
		Mc.boot();
		for (String cause : List.of(TraceService.UNDO_CAUSE, TraceService.UNDO_CAUSE + "/dependent", Turned.CAUSE + "/back", TorchTrail.CAUSE,
				TorchTrail.CAUSE + "/dependent", "ending:d/undo", TraceService.GIVE_BACK_CAUSE, "entity:dig_under", "lore:left/F07", "accident:sc15",
				"accident:missing_rung")) {
			assertFalse(RecordRules.causeCounts(cause), cause + " counted");
		}
		for (String cause : List.of(Turned.CAUSE, Tracks.CAUSE, Tracks.CAUSE + "/dependent", WhereHeStood.CAUSE, "dig:sc13", "world:scar")) {
			assertTrue(RecordRules.causeCounts(cause), cause + " did not count");
		}
	}

	/** The marks round-trip under their own key by the entry's place in the order; a file without the key (v1.3) loads with none. */
	@Test
	void theLedgerKeepsWhatWasChangedSinceUnderAKeyOfItsOwn() {
		Mc.boot();
		var ops = Mc.nbtOps();
		TraceLedger.Entry convert = new TraceLedger.Entry(TraceLedger.Kind.CONVERT, "test:fix-sc-a/codec", 3, GlobalPos.of(Level.OVERWORLD,
				new BlockPos(1, 2, 3)), Optional.empty(), Optional.of(SelfCreatedIntegrationTests.furnace(Direction.NORTH)), Optional.empty(), Optional.empty(), -1, -1, Optional.empty(),
				Optional.of(SelfCreatedIntegrationTests.furnace(Direction.EAST)));
		TraceLedger.Entry remove = new TraceLedger.Entry(TraceLedger.Kind.REMOVE, "test:fix-sc-a/codec", 3, GlobalPos.of(Level.OVERWORLD,
				new BlockPos(1, 3, 3)), Optional.empty(), Optional.of(Blocks.STONE.defaultBlockState()), Optional.empty(), Optional.empty(), -1, -1);
		net.minecraft.nbt.CompoundTag file = new net.minecraft.nbt.CompoundTag();
		net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
		list.add(TraceLedger.Entry.CODEC.encodeStart(ops, remove).getOrThrow());
		list.add(TraceLedger.Entry.CODEC.encodeStart(ops, convert).getOrThrow());
		file.put("entries", list);
		TraceLedger plain = TraceLedger.CODEC.parse(ops, file).getOrThrow();
		assertTrue(plain.entries().size() == 2 && plain.entries().stream().noneMatch(plain::changedSince), "a file without the key: " + plain.entries());
		file.put(TraceLedger.CHANGED_KEY, new net.minecraft.nbt.IntArrayTag(new int[] {0, 1, 7}));
		TraceLedger marked = TraceLedger.CODEC.parse(ops, file).getOrThrow();
		assertTrue(marked.changedSince(marked.entries().get(1)) && !marked.changedSince(marked.entries().get(0)),
				"the mark is not on the conversion alone: " + marked.entries());
		Tag saved = TraceLedger.CODEC.encodeStart(ops, marked).getOrThrow();
		TraceLedger again = TraceLedger.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(again.changedSince(again.entries().get(1)) && !again.changedSince(again.entries().get(0)), "the mark did not round-trip: " + saved);
	}
}

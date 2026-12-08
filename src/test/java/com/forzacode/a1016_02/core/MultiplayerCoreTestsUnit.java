package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link MultiplayerCoreTests} (no world needed). */
class MultiplayerCoreTestsUnit {
	/**
	 * The test and debug hook: any test can make known players in a private state, in first-join order, with their own
	 * first blocks and nothing else; adding one again keeps their place and records and only renames them.
	 */
	@Test
	void testsCanAddKnownPlayersToAPrivateState() {
		Mc.boot();
		HerobrineState state = new HerobrineState();
		UUID ann = UUID.randomUUID();
		UUID ben = UUID.randomUUID();
		PlacedBlock table = new PlacedBlock(GlobalPos.of(Level.OVERWORLD, new BlockPos(4, 64, 4)), Blocks.CRAFTING_TABLE.defaultBlockState());
		PlacedBlock other = new PlacedBlock(GlobalPos.of(Level.OVERWORLD, new BlockPos(9, 64, 9)), Blocks.CRAFTING_TABLE.defaultBlockState());
		assertTrue(state.addKnownPlayer(ann, "Ann", new HerobrineState.FirstBlocks(table, table, null)) && state.addKnownPlayer(ben, "Ben"),
				"a new player was not added");
		assertTrue(MultiplayerCoreTests.known(state).equals(List.of("Ann", "Ben")), "join order " + MultiplayerCoreTests.known(state));
		assertTrue(state.firstBlocks(ann).equals(new HerobrineState.FirstBlocks(table, table, null))
				&& state.firstBlocks(ben).equals(HerobrineState.FirstBlocks.NONE), "first blocks " + state.firstBlocks(ann) + " / " + state.firstBlocks(ben));
		assertTrue(state.playTicks(ann) == 0 && state.tension(ann) == 0.0 && state.markedDeaths(ann).isEmpty(), "Ann came with records of her own");
		assertFalse(state.addKnownPlayer(ann, "Annie", new HerobrineState.FirstBlocks(other, other, other)), "Ann was added twice");
		assertTrue(MultiplayerCoreTests.known(state).equals(List.of("Annie", "Ben")) && state.firstBlocks(ann).equals(new HerobrineState.FirstBlocks(table, table, other)),
				"adding Ann again moved her or replaced a first block: " + MultiplayerCoreTests.known(state) + " " + state.firstBlocks(ann));
	}

	/**
	 * The profile (D-066 M0, M2): F08 is fixed now, and the clue fragments past F30 are always enabled, old saves
	 * included: a v1.0 profile without F08 loads with it, and never lists the clues yet enables them.
	 */
	@Test
	void oldProfilesGainF08AndTheClues() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		WorldProfile rolled = WorldProfile.roll(7L, 11L);
		assertTrue(rolled.fragments().contains("F08") && WorldProfile.FIXED_FRAGMENTS.contains("F08"), "F08 is not fixed");
		CompoundTag tag = (CompoundTag) WorldProfile.CODEC.encodeStart(ops, rolled).getOrThrow();
		ListTag old = new ListTag();
		for (String id : rolled.fragments()) {
			if (!id.equals("F08")) {
				old.add(StringTag.valueOf(id));
			}
		}
		tag.put("fragments", old);
		WorldProfile loaded = WorldProfile.CODEC.parse(ops, tag).getOrThrow();
		assertTrue(loaded.fragments().contains("F08") && loaded.isEnabled("F08") && loaded.equals(rolled), "the old save did not gain F08");
		for (String id : WorldProfile.CLUE_FRAGMENTS) {
			assertTrue(loaded.isEnabled(id) && !loaded.fragments().contains(id), id + " is not always enabled, or is listed as rolled");
		}
		assertTrue(WorldProfile.allFragmentIds().size() == 30 + WorldProfile.CLUE_FRAGMENTS.size()
				&& WorldProfile.storyFragmentIds().size() == 30, "the id lists");
	}

	@Test
	void v1SaveLoadsAsOneKnownPlayer() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		UUID alex = UUID.fromString("00000000-0000-0000-0000-0000000a1016");
		PlacedBlock block = new PlacedBlock(GlobalPos.of(Level.OVERWORLD, new BlockPos(10, 64, 10)), Blocks.OAK_PLANKS.defaultBlockState());
		PlacedBlock chest = new PlacedBlock(GlobalPos.of(Level.OVERWORLD, new BlockPos(12, 64, 9)), Blocks.CHEST.defaultBlockState());
		HerobrineState.FirstBlocks firsts = new HerobrineState.FirstBlocks(block, null, chest);

		// state.dat as v1.0 wrote it: one subject, top-level firstBlocks and tension, the subject's play ticks in clock.
		CompoundTag v1 = new CompoundTag();
		v1.putString("stage", Stage.TRACES.name());
		v1.putDouble("attention", 12.0);
		v1.putDouble("tension", 37.5);
		v1.putLong("salt", 99L);
		v1.put("profile", WorldProfile.CODEC.encodeStart(ops, WorldProfile.roll(1L, 99L)).getOrThrow());
		v1.put("subject", HerobrineState.Subject.CODEC.encodeStart(ops, new HerobrineState.Subject(alex, "Alex")).getOrThrow());
		CompoundTag clock = new CompoundTag();
		clock.putLong("playTicks", 987_654L);
		clock.putLong("warpDays", 2L);
		v1.put("clock", clock);
		v1.put("firstBlocks", HerobrineState.FirstBlocks.CODEC.encodeStart(ops, firsts).getOrThrow());
		CompoundTag death = new CompoundTag();
		death.putString("cause", "fell");
		death.put("pos", GlobalPos.CODEC.encodeStart(ops, GlobalPos.of(Level.OVERWORLD, new BlockPos(3, 40, 3))).getOrThrow());
		death.putLong("day", 4L);
		ListTag deaths = new ListTag();
		deaths.add(death);
		v1.put("markedDeaths", deaths);

		HerobrineState loaded = HerobrineState.CODEC.parse(ops, v1).getOrThrow();
		assertTrue(loaded.players().equals(List.of(new HerobrineState.Subject(alex, "Alex"))), "players " + loaded.players());
		assertTrue(loaded.firstBlocks(alex).equals(firsts) && loaded.tension(alex) == 37.5, "first blocks / tension");
		assertTrue(loaded.playTicks(alex) == 987_654L && loaded.playTicks() == 987_654L && loaded.warpDays() == 2, "clocks");
		assertTrue(loaded.markedDeaths().size() == 1 && alex.equals(loaded.markedDeaths().getFirst().player())
				&& loaded.markedDeaths(alex).size() == 1, "the old death is not Alex's: " + loaded.markedDeaths());
		assertTrue(loaded.stage() == Stage.TRACES && loaded.attention() == 12.0, "the rest of the old save");

		// Saved again, it is in the new format, and it loads the same.
		CompoundTag saved = (CompoundTag) HerobrineState.CODEC.encodeStart(ops, loaded).getOrThrow();
		assertTrue(saved.contains("players") && !saved.contains("subject") && !saved.contains("firstBlocks") && !saved.contains("tension"),
				"saved keys " + saved.keySet());
		HerobrineState again = HerobrineState.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(again.players().equals(loaded.players()) && again.firstBlocks(alex).equals(firsts) && again.tension(alex) == 37.5
				&& again.playTicks(alex) == 987_654L && again.markedDeaths().equals(loaded.markedDeaths()), "the new format did not round-trip");

		// A friend who first takes part now starts with empty records, after Alex.
		UUID bob = UUID.randomUUID();
		again.recordPlayer(bob, "Bob");
		assertTrue(again.firstBlocks(bob).equals(HerobrineState.FirstBlocks.NONE) && again.playTicks(bob) == 0 && again.tension(bob) == 0.0
				&& MultiplayerCoreTests.known(again).equals(List.of("Alex", "Bob")), "the friend inherited Alex's records");

		// A v1.0 save from a world nobody ever joined has no known players.
		CompoundTag nobody = v1.copy();
		nobody.remove("subject");
		nobody.remove("firstBlocks");
		HerobrineState empty = HerobrineState.CODEC.parse(ops, nobody).getOrThrow();
		assertTrue(empty.players().isEmpty() && empty.tension(alex) == 0.0 && empty.markedDeaths().getFirst().player() == null, "nobody's save");
	}
}

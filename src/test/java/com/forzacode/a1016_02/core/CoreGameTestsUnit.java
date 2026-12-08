package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link CoreGameTests} (no world needed). */
class CoreGameTestsUnit {
	@Test
	void stateRoundTripsThroughCodec() {
		RegistryOps<Tag> ops = Mc.nbtOps();

		HerobrineState state = new HerobrineState();
		state.reroll(1234L, 5678L);
		state.addAttention(42.5);
		UUID first = UUID.fromString("00000000-0000-0000-0000-00000000a016");
		UUID friend = UUID.fromString("00000000-0000-0000-0000-00000000b016");
		state.recordPlayer(first, "subject");
		state.recordPlayer(friend, "friend");
		state.addTension(first, 140.0); // clamps to 100
		state.addTension(friend, 7.5);
		state.addPlayTicks(123_456L);
		state.addPlayTicks(first, 100_000L);
		state.addPlayTicks(friend, 2_000L);
		state.addWarpDays(3);
		state.setOwner("test:house", friend);
		state.setStopFired(true);
		state.setTellingStarted(true);
		state.markFragmentRead("F03");
		state.setFragmentPlaced("F01", GlobalPos.of(Level.OVERWORLD, new BlockPos(300, 64, -20)));
		state.addMarkedDeath(friend, new MarkedDeath("fell", GlobalPos.of(Level.NETHER, new BlockPos(1, 2, 3)), 9));
		state.recordFirst(first, HerobrineState.FirstKind.BLOCK, new PlacedBlock(GlobalPos.of(Level.OVERWORLD, BlockPos.ZERO), Blocks.OAK_PLANKS.defaultBlockState()));
		state.recordFirst(first, HerobrineState.FirstKind.CHEST, new PlacedBlock(GlobalPos.of(Level.OVERWORLD, new BlockPos(5, 5, 5)), Blocks.CHEST.defaultBlockState()));
		state.recordFirst(friend, HerobrineState.FirstKind.CRAFTING_TABLE, new PlacedBlock(GlobalPos.of(Level.NETHER, new BlockPos(7, 7, 7)),
				Blocks.CRAFTING_TABLE.defaultBlockState()));
		state.setEffects(new HerobrineState.Effects(true, 0.4F));
		state.setFlag("lore:f04_done", true);
		state.incrementTellingCount();
		state.incrementTellingCount();

		CompoundTag encoded = (CompoundTag) HerobrineState.CODEC.encodeStart(ops, state).getOrThrow();
		encoded.putString("stage", Stage.PROXIMITY.name());
		HerobrineState decoded = HerobrineState.CODEC.parse(ops, encoded).getOrThrow();
		Tag reencoded = HerobrineState.CODEC.encodeStart(ops, decoded).getOrThrow();

		assertTrue(encoded.equals(reencoded), "re-encoded state differs:\n" + encoded + "\n" + reencoded);
		assertTrue(decoded.stage() == Stage.PROXIMITY, "stage");
		assertTrue(decoded.attention() == 42.5 && decoded.tension(first) == 100.0 && decoded.tension(friend) == 7.5, "attention/tension");
		assertTrue(decoded.profile().equals(WorldProfile.roll(1234L, 5678L)) && decoded.salt() == 5678L, "profile/salt");
		assertTrue(decoded.players().equals(List.of(new HerobrineState.Subject(first, "subject"), new HerobrineState.Subject(friend, "friend"))),
				"players " + decoded.players());
		assertTrue(decoded.playTicks() == 123_456L && decoded.warpDays() == 3, "clock");
		assertTrue(decoded.playTicks(first) == 100_000L && decoded.playTicks(friend) == 2_000L, "per-player clocks");
		assertTrue(decoded.owner("test:house").equals(Optional.of(friend)) && decoded.owners().size() == 1, "owners " + decoded.owners());
		assertTrue(decoded.stopFired() && !decoded.listRead() && decoded.tellingStarted(), "story flags");
		assertTrue(decoded.fragmentsRead().equals(Set.of("F03")) && decoded.fragmentsPlaced().containsKey("F01"), "fragments");
		assertTrue(decoded.markedDeaths().equals(state.markedDeaths()) && decoded.markedDeaths(friend).size() == 1
				&& decoded.markedDeaths(first).isEmpty(), "marked deaths " + decoded.markedDeaths());
		assertTrue(decoded.firstBlocks(first).equals(state.firstBlocks(first)) && decoded.firstBlocks(first).craftingTable() == null
				&& decoded.firstBlocks(friend).equals(state.firstBlocks(friend)) && decoded.firstBlocks(friend).block() == null, "first blocks");
		assertTrue(!encoded.contains("subject") && !encoded.contains("firstBlocks") && !encoded.contains("tension"),
				"the new format still writes v1.0's single-subject fields: " + encoded.keySet());
		assertTrue(decoded.effects().equals(state.effects()) && decoded.hasFlag("lore:f04_done"), "effects/flags");
		assertTrue(decoded.tellingCount() == 2 && decoded.hasFlag(HerobrineState.TELLING_COUNT_FLAG + "=2")
				&& !decoded.hasFlag(HerobrineState.TELLING_COUNT_FLAG + "=1"), "telling count " + decoded.tellingCount() + " " + decoded.flags());

		// A world saved before tellingCount existed: the count comes from lore's flag, and counting goes on from it.
		CompoundTag legacy = encoded.copy();
		legacy.remove("tellingCount");
		HerobrineState old = HerobrineState.CODEC.parse(ops, legacy).getOrThrow();
		assertTrue(old.tellingCount() == 2 && old.incrementTellingCount() == 3 && old.hasFlag(HerobrineState.TELLING_COUNT_FLAG + "=3")
				&& old.flags().stream().filter(f -> f.startsWith(HerobrineState.TELLING_COUNT_FLAG)).count() == 1, "legacy telling count " + old.flags());
	}

	@Test
	void profileRollIsDeterministic() {
		Set<WorldProfile> distinct = new HashSet<>();
		for (long seed = -200; seed < 300; seed++) {
			long salt = seed * 0x5DEECE66DL + 11;
			WorldProfile a = WorldProfile.roll(seed, salt);
			WorldProfile b = WorldProfile.roll(seed, salt);
			assertTrue(a.equals(b), "roll is not deterministic for seed " + seed);
			assertTrue(a.fragments().containsAll(WorldProfile.FIXED_FRAGMENTS), "missing fixed fragments: " + a.fragments());
			int rolled = a.fragments().size() - WorldProfile.FIXED_FRAGMENTS.size();
			assertTrue(rolled >= WorldProfile.ROLLED_MIN && rolled <= WorldProfile.ROLLED_MAX, "rolled " + rolled + " fragments");
			WorldProfile.DEPENDENCIES.forEach((id, deps) -> {
				if (a.fragments().contains(id)) {
					assertTrue(a.fragments().containsAll(deps), id + " without " + deps);
				}
			});
			assertTrue(a.habits().size() == 2, "habits " + a.habits());
			if (seed == 42) {
				for (long other = 0; other < 20; other++) {
					distinct.add(WorldProfile.roll(seed, other));
				}
			}
		}
		assertTrue(distinct.size() > 1, "different salts gave the same profile (D-008)");
	}

	/** An old config file that still has the retired pacing keys (sightingMinDistance, stareSeconds) loads without errors. */
	@Test
	void oldConfigWithRetiredPacingKeysLoads() {
		String old = "{\"devFastMode\": false, \"devFastDivisor\": 60, \"pacing\": {\"sightingMinDistance\": 30, \"sightingMinSpacing\": 250,"
				+ " \"sightingsPerDayMax\": 1, \"stareSeconds\": 2.5}, \"sections\": {}}";
		ModConfig parsed = ModConfig.parse(old);
		assertTrue(parsed != null && parsed.pacing != null, "old config did not parse");
		assertTrue(parsed.pacing.sightingMinSpacing == 250 && parsed.pacing.sightingsPerDayMax == 1, "kept keys were not read");
	}
}

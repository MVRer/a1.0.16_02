package com.forzacode.a1016_02.lore;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.ArrayList;
import java.util.List;

import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.WorldProfile;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link LoreClueTests} (no world needed). */
class LoreClueTestsUnit {
	@Test
	void oldSavesGainF08AndTheClueFragments() {
		Mc.mod();
		// A v1.0 save: its profile lists F08 only if it rolled it. This one did not.
		RegistryOps<Tag> ops = Mc.nbtOps();
		WorldProfile rolled = WorldProfile.roll(3L, 5L);
		CompoundTag profile = (CompoundTag) WorldProfile.CODEC.encodeStart(ops, rolled).getOrThrow();
		ListTag old = new ListTag();
		rolled.fragments().stream().filter(id -> !id.equals("F08")).forEach(id -> old.add(StringTag.valueOf(id)));
		profile.put("fragments", old);
		CompoundTag tag = new CompoundTag();
		tag.putLong("salt", 5L);
		tag.put("profile", profile);
		HerobrineState state = HerobrineState.CODEC.parse(ops, tag).getOrThrow();
		assertTrue(state.profile().isEnabled("F08"), "the old save did not gain F08");
		List<String> placedNow = new ArrayList<>();
		for (String id : List.of("F08", "F35", "F36", "F38", "F39", "F40", "F41", "F42", "F43", "F44")) {
			assertTrue(state.profile().isEnabled(id), id + " is not enabled in the old save");
			assertTrue(FragmentServiceImpl.placeOnce(state, id, () -> placedNow.add(id)), id + " may not be placed in the old save");
			assertFalse(PlaceNotFound.mayTake(id), "place not found may take " + id + "'s place");
		}
		assertTrue(placedNow.size() == 10, "placed " + placedNow);
		// Each one once: once recorded, the placer is never asked again.
		state.setFragmentPlaced("F42", GlobalPos.of(Level.OVERWORLD, new BlockPos(1, 1, 1)));
		assertTrue(FragmentServiceImpl.placeOnce(state, "F42", () -> {
			fail("F42 was placed twice");
			return false;
		}), "a placed clue reads as not placed");
	}
}

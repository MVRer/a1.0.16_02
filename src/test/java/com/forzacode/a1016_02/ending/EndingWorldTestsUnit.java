package com.forzacode.a1016_02.ending;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.forzacode.a1016_02.ending.EndingBeats.B;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link EndingWorldTests} (no world needed). */
class EndingWorldTestsUnit {
	@Test
	void theEndingStateSurvivesASave() {
		Mc.boot(); // GlobalPos and the codecs need the registries
		EndingState d = new EndingState();
		GlobalPos home = GlobalPos.of(Level.OVERWORLD, new BlockPos(10, 64, -20));
		d.setStopSeenAt(1000);
		d.recordTelling(2000, true);
		d.setHome(home);
		d.setHousePeak(40);
		d.addOwnBroken();
		d.addHeld("F05");
		d.addBurned("F02");
		d.setPath(EndingPath.B, 3000, "kept telling");
		d.setLastArmPlay(77000);
		d.setQuietUntil(123456);
		d.setFinalTrap(new EndingState.Trap("dark_corner", home));
		d.setProgress(EndingPath.B, B.DOORWAY.ordinal(), 4000);
		d.setProgress(EndingPath.A, EndingBeats.A.SIGN.ordinal(), 4000);
		d.setDeath(home, 3500);
		d.setHouse(home);
		d.setF20Placed(true);
		UUID mob = UUID.randomUUID();
		d.addWaiter(new EndingState.Waiter(mob, new BlockPos(1, 2, 3), new BlockPos(1, 2, 4), 4100));
		d.log("a line");
		d.setEnded(5000);
		UUID friend = UUID.randomUUID();
		UUID other = UUID.randomUUID();
		d.finishLine(friend);
		d.finishLine(other);
		d.addHeld("F09", friend);
		Tag tag = EndingState.CODEC.encodeStart(NbtOps.INSTANCE, d).getOrThrow();
		EndingState back = EndingState.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(List.copyOf(back.finishedLines()).equals(List.of(friend, other)) && back.keeper("F09").equals(Optional.of(friend)),
				"the finished lines or the fragments' keepers were not kept: " + back.finishedLines());
		// A v1.0 ending.dat (no group at all): it loads with every line open and no keepers, the rest as it was.
		net.minecraft.nbt.CompoundTag v1 = ((net.minecraft.nbt.CompoundTag) tag).copy();
		v1.remove("group");
		EndingState old = EndingState.CODEC.parse(NbtOps.INSTANCE, v1).getOrThrow();
		assertTrue(old.finishedLines().isEmpty() && old.keeper("F09").isEmpty() && old.path() == EndingPath.B && old.home().equals(Optional.of(home))
				&& old.unburned().equals(Set.of("F05", "F09")), "an old ending.dat did not load as it was");
		assertTrue(back.path() == EndingPath.B && back.reason().equals("kept telling") && back.pathSince() == 3000, "the path was not kept");
		assertTrue(back.progress(EndingPath.B) == B.DOORWAY.ordinal() && back.progress(EndingPath.A) == EndingBeats.A.SIGN.ordinal(),
				"the progress was not kept: " + back.allProgress());
		assertTrue(back.stopSeenAt() == 1000 && back.lastNamedAt() == 2000 && back.tellingsSinceStop() == 1, "the watch was not kept");
		assertTrue(back.home().equals(Optional.of(home)) && back.housePeak() == 40 && back.ownBroken() == 1 && back.fragmentsBurned() == 1
				&& back.everHeld().equals(Set.of("F02", "F05", "F09")) && back.unburned().equals(Set.of("F05", "F09")), "C's work was not kept");
		assertTrue(back.lastArmPlay() == 77000 && back.quietUntil() == 123456
				&& back.finalTrap().equals(Optional.of(new EndingState.Trap("dark_corner", home))), "the arm memory was not kept");
		assertTrue(back.deathPos().equals(Optional.of(home)) && back.house().equals(Optional.of(home)) && back.f20Placed(), "the beats were not kept");
		assertTrue(back.waiters().size() == 1 && back.waiters().getFirst().mob().equals(mob) && back.waiters().getFirst().since() == 4100,
				"the waiters were not kept");
		assertTrue(back.ended() && back.endedAt() == 5000 && back.log().contains("a line"), "the end was not kept");
	}
}

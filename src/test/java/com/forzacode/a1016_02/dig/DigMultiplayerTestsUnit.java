package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link DigMultiplayerTests} (no world needed). */
class DigMultiplayerTestsUnit {
	/**
	 * One network per distinct base: a friend's base within {@code networkShareDistance} shares the founder's network
	 * (and becomes one of its owners), a far base gets its own after its nights; never one under a base its player
	 * never came home to, and never more than {@code networkMaxPerWorld}.
	 */
	@Test
	void networksPerBaseWithSharedBasesSharingOne() {
		DigConfig config = new DigConfig();
		config.networkMaxPerWorld = 2;
		DigData data = new DigData();
		UUID alex = UUID.randomUUID();
		UUID sam = UUID.randomUUID();
		UUID kim = UUID.randomUUID();
		UUID lee = UUID.randomUUID();
		UUID max = UUID.randomUUID();
		GlobalPos home = GlobalPos.of(Level.OVERWORLD, new BlockPos(100, 70, 100));
		GlobalPos samHome = GlobalPos.of(home.dimension(), home.pos().east(20));
		GlobalPos kimHome = GlobalPos.of(home.dimension(), home.pos().east(500));
		GlobalPos leeHome = GlobalPos.of(home.dimension(), home.pos().east(1000));
		GlobalPos maxHome = GlobalPos.of(home.dimension(), home.pos().west(800));
		long night = 5;
		UnderYou.see(data, alex, home, night, true, config);
		UnderYou.see(data, sam, samHome, night, true, config);
		UnderYou.see(data, kim, kimHome, night, true, config);
		UnderYou.see(data, lee, leeHome, night, true, config);
		UnderYou.see(data, max, maxHome, night, false, config); // a respawn point Max never came home to
		long later = night + config.networkStartAfterNights;

		Network shared = UnderYou.active(data, alex, home, later, config, false);
		assertTrue(shared != null && shared.founder().equals(Optional.of(alex)), "Alex's base got no network");
		assertTrue(UnderYou.active(data, sam, samHome, later, config, false) == shared && shared.owners().equals(List.of(alex, sam)),
				"Sam's base next door did not share Alex's network: " + shared.owners());
		assertTrue(data.networkFor(home.dimension(), samHome.pos(), config.networkShareDistance) == shared, "the shared network is not found from Sam's base");
		Network far = UnderYou.active(data, kim, kimHome, later, config, false);
		assertTrue(far != null && far != shared && far.founder().equals(Optional.of(kim)) && data.networks.size() == 2, "Kim's far base got no network of its own");
		assertTrue(UnderYou.active(data, lee, leeHome, later, config, false) == null && data.networks.size() == 2, "a third network past the cap");

		config.networkMaxPerWorld = 6;
		assertTrue(UnderYou.active(data, max, maxHome, later + 10, config, false) == null, "a network under a base its player never came home to");
		UnderYou.see(data, max, maxHome, later + 10, true, config);
		assertTrue(UnderYou.active(data, max, maxHome, later + 10, config, false) != null && data.networks.size() == 3,
				"Max's base, once he came home, never got its network");
	}

	/**
	 * D-062.8: a {@code dig.dat} from before multiplayer (one top-level {@code baseSeen}, a network without owners)
	 * loads, waits while nobody is known, then becomes the first known player's: their base seen (at home), the
	 * network theirs. Once only; the result survives a save.
	 */
	@Test
	void oldDigSaveLoadsAsTheFirstPlayers() {
		BlockPos base = new BlockPos(40, 70, -12);
		Network net = new Network(Level.OVERWORLD, base);
		net.addAnchor(base.offset(2, -12, 0), false);
		net.nights = 3;
		CompoundTag saved = net.save();
		saved.remove("owners");
		ListTag networks = new ListTag();
		networks.add(saved);
		CompoundTag tag = new CompoundTag();
		tag.put("networks", networks);
		tag.putString("baseSeenDimension", Level.OVERWORLD.identifier().toString());
		tag.putLong("baseSeen", base.asLong());
		tag.putLong("baseSeenNight", 4);

		DigData old = DigData.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
		assertTrue(old.hasLegacy() && old.networks().getFirst().owners().isEmpty(), "not an old save");
		assertFalse(old.adoptLegacy(Optional.empty()), "adopted with nobody known");
		UUID subject = UUID.randomUUID();
		assertTrue(old.adoptLegacy(Optional.of(subject)), "the first known player did not adopt it");
		assertTrue(old.networks().getFirst().owners().equals(List.of(subject)), "the old network is not theirs");
		assertTrue(old.baseSeen(subject).equals(Optional.of(new DigData.BaseSeen(GlobalPos.of(Level.OVERWORLD, base), 4, true))),
				"the old base is not theirs: " + old.baseSeen(subject));
		assertFalse(old.hasLegacy() || old.adoptLegacy(Optional.of(UUID.randomUUID())), "adopted twice");

		Tag again = DigData.CODEC.encodeStart(NbtOps.INSTANCE, old).getOrThrow();
		DigData back = DigData.CODEC.parse(NbtOps.INSTANCE, again).getOrThrow();
		assertTrue(!back.hasLegacy() && back.networks().getFirst().owners().equals(List.of(subject)) && back.baseSeen(subject).equals(old.baseSeen(subject))
				&& back.networks().getFirst().nights() == 3, "the adopted save does not round-trip");
	}
}

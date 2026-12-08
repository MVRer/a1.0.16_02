package com.forzacode.a1016_02.dig;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.forzacode.a1016_02.testing.Mc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;

import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link DigGameTests} (no world needed). */
class DigGameTestsUnit {
	@Test
	void networkWaitsForTheFirstNightsInABase() {
		DigConfig config = new DigConfig();
		DigData data = new DigData();
		UUID alex = UUID.randomUUID();
		GlobalPos base = GlobalPos.of(Level.OVERWORLD, new BlockPos(100, 70, 100));
		UnderYou.see(data, alex, base, 3, false, config);
		assertTrue(UnderYou.active(data, alex, base, 3 + config.networkStartAfterNights, config, false) == null,
				"started under a base its player never came home to");
		UnderYou.see(data, alex, base, 3, true, config);
		assertTrue(UnderYou.active(data, alex, base, 3, config, false) == null, "started on the night the base was first seen");
		Network net = UnderYou.active(data, alex, base, 3 + config.networkStartAfterNights, config, false);
		assertTrue(net != null && net.base.equals(base.pos()) && net.founder().equals(Optional.of(alex)),
				"did not start after " + config.networkStartAfterNights + " nights");
		GlobalPos nearby = GlobalPos.of(base.dimension(), base.pos().east(10));
		UnderYou.see(data, alex, nearby, 9, true, config);
		assertTrue(UnderYou.active(data, alex, nearby, 9, config, false) == net, "a nearby base got a new network");
		GlobalPos moved = GlobalPos.of(base.dimension(), base.pos().east(config.networkBaseMoveDistance + 50));
		UnderYou.see(data, alex, moved, 9, true, config);
		assertTrue(UnderYou.active(data, alex, moved, 9, config, false) == null && data.networks.size() == 1, "a moved base started at once");
		assertTrue(UnderYou.active(data, alex, moved, 9 + config.networkStartAfterNights, config, false) != null && data.networks.size() == 2,
				"a moved base never got its own network");
		net.creditNights(4, config);
		int budget = net.budget;
		net.creditNights(4, config);
		assertTrue(net.budget == budget && net.nights == 1, "the same night was credited twice");
		net.creditNights(6, config);
		assertTrue(net.nights == 3 && net.budget == budget + 2 * config.networkBlocksPerNight, "missed nights not credited");
	}

	@Test
	void digDataRoundTrips() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		DigData data = new DigData();
		Network net = new Network(Level.OVERWORLD, new BlockPos(10, 70, -4));
		net.depth = 58;
		net.addAnchor(new BlockPos(12, 58, -2), false);
		net.addAnchor(new BlockPos(13, 58, -2), false);
		net.addAnchor(new BlockPos(13, 59, -2), true);
		net.heads.add(new Network.Head(new BlockPos(13, 58, -2), Direction.EAST, 5));
		net.bedHead = new BlockPos(10, 70, -4);
		net.alcove = new BlockPos(1, 2, 3);
		net.lastNight = 7;
		net.nights = 4;
		net.budget = 3;
		net.chest = new BlockPos(1, 2, 3);
		net.stacksRestored = 2;
		net.restoredNight = 6;
		net.restoredTonight = 1;
		data.networks.add(net);
		GrowingTunnel tunnel = new GrowingTunnel(Level.OVERWORLD, new BlockPos(0, 64, 0), new BlockPos(40, 64, 0), Direction.WEST);
		tunnel.anchors.add(new BlockPos(40, 64, 0));
		tunnel.visited = true;
		data.growing = tunnel;
		data.tunnels.add(new DigData.CardTunnel(Level.OVERWORLD, List.of(new BlockPos(5, 5, 5)), "plain", 3));
		data.explored(Level.OVERWORLD).add(new BlockPos(1, 1, 1), 10);
		data.once.add("mining_that_moves@PROXIMITY");

		Tag saved = DigData.CODEC.encodeStart(ops, data).getOrThrow();
		DigData loaded = DigData.CODEC.parse(ops, saved).getOrThrow();
		Network back = loaded.network().orElseThrow();
		assertTrue(back.anchors.equals(net.anchors) && back.cells.equals(net.cells) && back.shaftAnchors.equals(net.shaftAnchors), "anchors");
		assertTrue(back.depth == 58 && back.lastNight == 7 && back.nights == 4 && back.budget == 3 && net.alcove.equals(back.alcove)
				&& net.bedHead.equals(back.bedHead) && back.heads.size() == 1 && back.heads.getFirst().dir == Direction.EAST, "network fields");
		assertTrue(net.chest.equals(back.chest) && back.stacksRestored == 2 && back.restoredNight == 6 && back.restoredTonight == 1,
				"restored stacks");
		GrowingTunnel t = loaded.growing().orElseThrow();
		assertTrue(t.anchors.equals(tunnel.anchors) && t.visited && t.dir == Direction.WEST && t.first.equals(tunnel.first), "growing tunnel");
		assertTrue(loaded.tunnels.size() == 1 && loaded.hasOnce("mining_that_moves@PROXIMITY")
				&& loaded.explored(Level.OVERWORLD).contains(new BlockPos(1, 1, 1)), "tunnels, once, explored");
		assertTrue(loaded.tunnelCells(Level.OVERWORLD).contains(new BlockPos(13, 60, -1).asLong()), "tunnel index");
	}
}

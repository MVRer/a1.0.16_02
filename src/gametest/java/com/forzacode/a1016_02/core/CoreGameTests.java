package com.forzacode.a1016_02.core;

import java.util.List;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Core game tests (plus v1.3's {@link HeKnowsCoreTests}, then {@link TraceGameTests}). Same package as core so they can
 * reach package-private setters.
 */
public class CoreGameTests extends HeKnowsCoreTests {
	@GameTest
	public void outOfViewBehindWallNotInFront(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		// A stone wall at z=3 covering x 0..2: the left target hides behind it, the right one is in the open.
		for (int x = 0; x <= 2; x++) {
			for (int y = 0; y <= 7; y++) {
				helper.setBlock(x, y, 3, Blocks.STONE);
			}
		}
		BlockPos hidden = helper.absolutePos(new BlockPos(1, 2, 6));
		BlockPos open = helper.absolutePos(new BlockPos(6, 2, 6));
		BlockPos behind = helper.absolutePos(new BlockPos(1, 2, 0)).north(6);
		helper.setBlock(1, 2, 6, Blocks.DIRT);
		helper.setBlock(6, 2, 6, Blocks.DIRT);

		// A player-shaped viewpoint at (1.5, 1, 0.5), looking south (+z), toward the wall.
		Player player = helper.makeMockServerPlayer(GameType.SURVIVAL);
		player.snapTo(helper.absoluteVec(new Vec3(1.5, 1.0, 0.5)), 0.0F, 0.0F);
		List<TraceService.Viewer> viewers = List.of(TraceService.Viewer.of(player, 8));

		helper.assertTrue(TraceService.isOutOfView(level, new AABB(hidden), viewers, 3, 160), "a block behind the wall counts as in view");
		helper.assertFalse(TraceService.isOutOfView(level, new AABB(open), viewers, 3, 160), "a block in the open in front counts as out of view");
		helper.assertTrue(TraceService.isOutOfView(level, new AABB(behind), viewers, 3, 160), "a block behind the viewer counts as in view");
		BlockPos near = helper.absolutePos(new BlockPos(1, 1, 0)).north(2);
		helper.assertFalse(TraceService.isOutOfView(level, new AABB(near), viewers, 3, 160), "a block within 3 blocks counts as out of view");
		helper.succeed();
	}

	@GameTest
	public void footprintTracksPlacedAndDug(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		PlayerWatch watch = Services.watch();
		BlockPos placed = helper.absolutePos(new BlockPos(5, 1, 5));
		BlockPos dug = helper.absolutePos(new BlockPos(6, 1, 1));
		helper.setBlock(5, 1, 5, Blocks.OAK_PLANKS);

		watch.onPlaced((ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL), level, placed, Blocks.OAK_PLANKS.defaultBlockState());
		watch.onBroken(level, dug);

		helper.assertTrue(watch.wasPlacedByPlayer(level, placed) && !watch.wasDugByPlayer(level, placed), "placed block not recorded");
		helper.assertTrue(watch.wasDugByPlayer(level, dug) && !watch.wasPlacedByPlayer(level, dug), "dug block not recorded");
		helper.assertTrue(watch.placedNear(level, placed.offset(3, 0, -3), 4, Blocks.OAK_PLANKS).contains(placed), "placedNear missed it");
		helper.assertTrue(watch.placedNear(level, placed, 4, Blocks.STONE).isEmpty(), "placedNear ignored the block filter");
		helper.assertTrue(watch.dugNear(level, dug.offset(-2, 1, 2), 2).contains(dug) && watch.dugNear(level, dug.offset(10, 0, 0), 4).isEmpty(), "dugNear");

		watch.onBroken(level, placed); // breaking a player-placed block is not digging
		helper.assertTrue(!watch.wasPlacedByPlayer(level, placed) && !watch.wasDugByPlayer(level, placed), "broken placed block");

		// A block placed in a dug cell and broken again (a torch picked up): the cell is dug again, never natural.
		watch.onPlaced((ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL), level, dug, Blocks.TORCH.defaultBlockState());
		helper.assertTrue(watch.wasPlacedByPlayer(level, dug) && !watch.wasDugByPlayer(level, dug), "a block placed in a dug cell");
		watch.onBroken(level, dug);
		helper.assertTrue(watch.wasDugByPlayer(level, dug) && !watch.wasPlacedByPlayer(level, dug), "the dug cell lost its mark to a place and break");
		helper.succeed();
	}

	@GameTest
	public void removeWritesLedgerAndBatchCommits(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos pos = helper.absolutePos(new BlockPos(4, 1, 4));
		helper.setBlock(4, 1, 4, Blocks.COBBLESTONE);
		int before = TraceLedger.get(level.getServer()).entries().size();

		// No real players are in the test level, so everything is out of view.
		helper.assertTrue(Services.traces().isOutOfView(level, pos), "no players, yet in view");
		helper.assertTrue(Services.traces().remove(level, pos, "test:remove"), "remove failed");
		helper.assertTrue(level.getBlockState(pos).isAir(), "block still there");
		List<TraceLedger.Entry> entries = TraceLedger.get(level.getServer()).entries();
		helper.assertTrue(entries.size() == before + 1 && entries.getLast().cause().equals("test:remove")
				&& entries.getLast().state().orElseThrow().is(Blocks.COBBLESTONE), "ledger entry missing");

		BlockPos a = helper.absolutePos(new BlockPos(2, 1, 2));
		BlockPos b = helper.absolutePos(new BlockPos(3, 1, 2));
		helper.setBlock(2, 1, 2, Blocks.GRASS_BLOCK);
		boolean committed = Services.traces().batch(level, "test:batch").convert(a, Blocks.DIRT.defaultBlockState())
				.leave(b, Blocks.GLOWSTONE.defaultBlockState()).commit();
		helper.assertTrue(committed && level.getBlockState(a).is(Blocks.DIRT) && level.getBlockState(b).is(Blocks.GLOWSTONE), "batch did not apply");
		helper.succeed();
	}

}

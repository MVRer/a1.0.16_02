package com.forzacode.a1016_02.core;

import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.ending.d.Undo;
import com.forzacode.a1016_02.world.sc.Turned;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * SC-5, the self-created layer put together (docs/SELF_CREATED.md): core's CONVERT undo takes back a conversion of a
 * block a player placed as long as the block is still what the conversion left (so Ending D turns 08's blocks back),
 * and blocks it once the block changed since; an entry ledgered before the ledger kept that block keeps the old rule;
 * the ledger keeps it under a key of its own; and the statistics (14 d) never count an undo's edits or 08's turning
 * back.
 */
public class SelfCreatedIntegrationTests {
	static BlockState furnace(Direction facing) {
		return Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, facing);
	}

	private static List<TraceLedger.Entry> entries(MinecraftServer server, String cause) {
		return TraceLedger.get(server).entries().stream().filter(e -> e.cause().equals(cause)).toList();
	}

	/** A furnace a player placed at {@code rel}, on a stone floor. */
	private static BlockPos placed(GameTestHelper helper, ServerPlayer player, BlockPos rel, Direction facing) {
		ServerLevel level = helper.getLevel();
		helper.setBlock(rel.below(), Blocks.STONE);
		helper.setBlock(rel, furnace(facing));
		BlockPos at = helper.absolutePos(rel);
		Services.watch().onPlaced(player, level, at, furnace(facing));
		return at;
	}

	/**
	 * A conversion of a block a player placed (a furnace turned) keeps the block it left; its undo turns it back while it
	 * is still exactly that (DONE, both entries gone), and answers BLOCKED once the block changed since (the player turned
	 * it again); Ending D's afterward gives it back the same way. An entry from before the ledger kept that block keeps
	 * the old rule: a block a player placed is theirs (BLOCKED).
	 */
	@GameTest
	public void aConvertedPlacedBlockGoesBackUntilItChangesSince(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		TraceService traces = Services.traces().forced();
		String cause = "test:sc5/convert/" + helper.absolutePos(BlockPos.ZERO).toShortString();
		String undo = "test:sc5/undo/" + helper.absolutePos(BlockPos.ZERO).toShortString();

		BlockPos turned = placed(helper, player, new BlockPos(1, 1, 1), Direction.NORTH);
		helper.assertTrue(Services.watch().wasPlacedByPlayer(level, turned), "setup: not marked placed");
		helper.assertTrue(traces.convert(level, turned, furnace(Direction.EAST), cause), "the conversion was refused");
		TraceLedger.Entry entry = entries(server, cause).getFirst();
		helper.assertTrue(entry.kind() == TraceLedger.Kind.CONVERT && entry.after().equals(Optional.of(furnace(Direction.EAST)))
				&& entry.state().equals(Optional.of(furnace(Direction.NORTH))), "the entry: " + entry);
		helper.assertTrue(traces.undo(level, entry, undo) == TraceService.UndoResult.DONE, "a placed block he turned was not turned back");
		helper.assertTrue(level.getBlockState(turned) == furnace(Direction.NORTH) && entries(server, cause).isEmpty() && entries(server, undo).isEmpty(),
				"not back, or the ledger kept an entry: " + level.getBlockState(turned));

		BlockPos changed = placed(helper, player, new BlockPos(3, 1, 1), Direction.NORTH);
		helper.assertTrue(traces.convert(level, changed, furnace(Direction.EAST), cause), "the second conversion was refused");
		TraceLedger.Entry second = entries(server, cause).getFirst();
		helper.setBlock(new BlockPos(3, 1, 1), furnace(Direction.SOUTH));
		Services.watch().onPlaced(player, level, changed, furnace(Direction.SOUTH));
		helper.assertTrue(traces.undo(level, second, undo) == TraceService.UndoResult.BLOCKED, "a block changed since was taken back");
		helper.assertTrue(level.getBlockState(changed) == furnace(Direction.SOUTH) && entries(server, cause).size() == 1, "the player's change was lost");
		TraceLedger.get(server).remove(second);

		BlockPos ending = placed(helper, player, new BlockPos(5, 1, 1), Direction.WEST);
		String turnedCause = Turned.CAUSE + "/test/" + helper.absolutePos(BlockPos.ZERO).toShortString();
		helper.assertTrue(traces.convert(level, ending, furnace(Direction.SOUTH), turnedCause), "the third conversion was refused");
		TraceLedger.Entry third = entries(server, turnedCause).getFirst();
		helper.assertTrue(Undo.undo(server, third, traces) == Undo.Result.DONE && level.getBlockState(ending) == furnace(Direction.WEST)
				&& entries(server, turnedCause).isEmpty(), "Ending D did not turn it back: " + level.getBlockState(ending));

		BlockPos old = placed(helper, player, new BlockPos(1, 1, 3), Direction.EAST);
		TraceLedger.Entry before = TraceLedger.get(server).add(new TraceLedger.Entry(TraceLedger.Kind.CONVERT, cause, 0, GlobalPos.of(level.dimension(), old),
				Optional.empty(), Optional.of(furnace(Direction.NORTH)), Optional.empty(), Optional.empty(), -1, -1));
		helper.assertTrue(before.after().isEmpty() && traces.undo(level, before, undo) == TraceService.UndoResult.BLOCKED
				&& level.getBlockState(old) == furnace(Direction.EAST), "an entry from before took a placed block back");
		TraceLedger.get(server).remove(before);
		helper.succeed();
	}

	// --- fixed in review (R7 M1, L3): what a conversion changed, and who changed it since ---

	/**
	 * Core's own edits never mark a conversion changed: a second conversion of the same block, and its undo, leave the
	 * first one to turn back (newest first, both DONE). A turn back keeps what vanilla changed since (a lit furnace stays
	 * lit). A change from outside core in what the conversion set marks it for good, even once it is back.
	 */
	@GameTest
	public void aConversionIsChangedSinceOnlyByWhatIsNotCore(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		TraceService traces = Services.traces().forced();
		String cause = "test:fix-sc-a/convert/" + helper.absolutePos(BlockPos.ZERO).toShortString();
		String undo = "test:fix-sc-a/undo/" + helper.absolutePos(BlockPos.ZERO).toShortString();
		TraceLedger ledger = TraceLedger.get(server);

		BlockPos twice = placed(helper, player, new BlockPos(1, 1, 1), Direction.NORTH);
		helper.assertTrue(traces.convert(level, twice, furnace(Direction.EAST), cause) && traces.convert(level, twice, furnace(Direction.SOUTH), cause),
				"the conversions were refused");
		List<TraceLedger.Entry> both = entries(server, cause);
		helper.assertTrue(both.size() == 2 && both.stream().noneMatch(ledger::changedSince), "core's own second turn marked the first: " + both);
		level.setBlock(twice, level.getBlockState(twice).setValue(FurnaceBlock.LIT, true), net.minecraft.world.level.block.Block.UPDATE_ALL);
		helper.assertTrue(traces.undo(level, both.get(1), undo) == TraceService.UndoResult.DONE && !ledger.changedSince(both.get(0))
				&& traces.undo(level, both.get(0), undo) == TraceService.UndoResult.DONE, "not both turned back");
		BlockState back = level.getBlockState(twice);
		helper.assertTrue(back == furnace(Direction.NORTH).setValue(FurnaceBlock.LIT, true) && entries(server, cause).isEmpty() && entries(server, undo).isEmpty(),
				"not back as it was with vanilla's lit kept: " + back);

		BlockPos turned = placed(helper, player, new BlockPos(3, 1, 1), Direction.NORTH);
		helper.assertTrue(traces.convert(level, turned, furnace(Direction.EAST), cause), "the conversion was refused");
		TraceLedger.Entry entry = entries(server, cause).getFirst();
		helper.setBlock(new BlockPos(3, 1, 1), furnace(Direction.WEST));
		helper.setBlock(new BlockPos(3, 1, 1), furnace(Direction.EAST));
		helper.assertTrue(ledger.changedSince(entry) && traces.undo(level, entry, undo) == TraceService.UndoResult.BLOCKED
				&& level.getBlockState(turned) == furnace(Direction.EAST), "a block the player turned and turned back was taken");
		ledger.remove(entry);
		helper.succeed();
	}

}

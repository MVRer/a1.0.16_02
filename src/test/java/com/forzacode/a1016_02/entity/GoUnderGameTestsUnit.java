package com.forzacode.a1016_02.entity;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.core.TraceLedger;
import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link GoUnderGameTests} (no world needed). */
class GoUnderGameTestsUnit {
	private static TraceLedger.Entry entry(String cause, BlockPos pos, Block block) {
		return new TraceLedger.Entry(TraceLedger.Kind.REMOVE, cause, 0, GlobalPos.of(Level.OVERWORLD, pos), Optional.empty(),
				Optional.of(block.defaultBlockState()), Optional.empty(), Optional.empty(), -1, -1);
	}

	@Test
	void theCoverComesOnlyFromHisOwnShaft() {
		Mc.boot();
		BlockPos top = new BlockPos(100, 64, -40);
		GoUnder.Plan plan = new GoUnder.Plan(top, 5);
		String cause = GoUnder.CAUSE + "/abc";
		List<TraceLedger.Entry> dug = new ArrayList<>();
		dug.add(entry(cause, top, Blocks.GRASS_BLOCK));
		dug.add(entry(cause, top.below(1), Blocks.DIRT));
		dug.add(entry(cause, top.below(2), Blocks.DIRT));
		dug.add(entry(cause, top.below(3), Blocks.GRAVEL));
		dug.add(entry(cause, top.below(4), Blocks.STONE));
		// Not his shaft: above it, below it, the next column. (The ledger's own cause filter is core's figureDug.)
		dug.add(entry(cause, top.above(), Blocks.DIRT));
		dug.add(entry(cause, top.below(5), Blocks.DIRT));
		dug.add(entry(cause, top.east().below(1), Blocks.DIRT));
		List<GoUnder.Fill<TraceLedger.Entry>> fills = GoUnder.chooseEntries(plan, dug);
		assertTrue(fills.size() == 2, "fills " + fills.size());
		assertTrue(fills.get(0).target().equals(top.below(1)) && fills.get(1).target().equals(top), "targets " + fills);
		for (GoUnder.Fill<TraceLedger.Entry> fill : fills) {
			assertTrue(plan.inShaft(fill.item().pos().pos()) && plan.inCover(fill.target()), "outside his shaft: " + fill);
		}
		// Bare dirt on top (the clue), from just under the grass; the next dirt under it, never the gravel.
		assertTrue(fills.get(1).item().pos().pos().equals(top.below(1)) && fills.get(1).item().state().orElseThrow().is(Blocks.DIRT), "top " + fills.get(1));
		assertTrue(fills.get(0).item().pos().pos().equals(top.below(2)), "under the top " + fills.get(0));
		// No dirt in the shaft, no bare dirt to bring up: no going under there (grass over stone or sand, rock, beach).
		for (List<Block> shaft : List.of(List.of(Blocks.GRASS_BLOCK, Blocks.STONE, Blocks.STONE, Blocks.STONE),
				List.of(Blocks.GRASS_BLOCK, Blocks.SAND, Blocks.SAND, Blocks.SANDSTONE), List.of(Blocks.STONE, Blocks.STONE, Blocks.ANDESITE, Blocks.STONE),
				List.of(Blocks.SAND, Blocks.SAND, Blocks.SAND, Blocks.SANDSTONE))) {
			List<TraceLedger.Entry> noDirt = new ArrayList<>();
			for (int k = 0; k < shaft.size(); k++) {
				noDirt.add(entry(cause, top.below(k), shaft.get(k)));
			}
			assertTrue(GoUnder.chooseEntries(new GoUnder.Plan(top, 4), noDirt).isEmpty(), "covered without bare dirt on top: " + shaft);
		}
		// Sand over dirt: the dirt comes up on top, something that stays put under it.
		List<TraceLedger.Entry> sandOverDirt = List.of(entry(cause, top, Blocks.SAND), entry(cause, top.below(1), Blocks.SAND),
				entry(cause, top.below(2), Blocks.DIRT), entry(cause, top.below(3), Blocks.STONE));
		List<GoUnder.Fill<TraceLedger.Entry>> sandFills = GoUnder.chooseEntries(new GoUnder.Plan(top, 4), sandOverDirt);
		assertTrue(sandFills.get(1).item().state().orElseThrow().is(Blocks.DIRT) && !GoUnder.falls(sandFills.get(0).item().state().orElseThrow()),
				"sand over dirt " + sandFills);
		// A dirt top brings up its own block.
		List<TraceLedger.Entry> dirtTop = List.of(entry(cause, top, Blocks.COARSE_DIRT), entry(cause, top.below(1), Blocks.DIRT),
				entry(cause, top.below(2), Blocks.DIRT), entry(cause, top.below(3), Blocks.STONE));
		assertTrue(GoUnder.chooseEntries(new GoUnder.Plan(top, 4), dirtTop).get(1).item().pos().pos().equals(top), "dirt top");
		// Nothing that stays put: no cover, so no going under there.
		List<TraceLedger.Entry> dunes = List.of(entry(cause, top, Blocks.SAND), entry(cause, top.below(1), Blocks.SAND), entry(cause, top.below(2), Blocks.GRAVEL),
				entry(cause, top.below(3), Blocks.SAND));
		assertTrue(GoUnder.chooseEntries(new GoUnder.Plan(top, 4), dunes).isEmpty(), "covered with sand over an open shaft");
		// The plan's own geometry.
		assertTrue(plan.inShaft(top) && plan.inShaft(top.below(4)) && !plan.inShaft(top.below(5)) && !plan.inShaft(top.above())
				&& !plan.inShaft(top.north()), "inShaft");
		assertTrue(plan.inCover(top) && plan.inCover(top.below(1)) && !plan.inCover(top.below(2)), "inCover");
		assertTrue(plan.bottom().equals(top.below(4)) && plan.cover().equals(List.of(top.below(1), top)), "bottom and cover");
		// The config: never shallower than 4, never more than 8, min under max; the chance between 0 and 1.
		EntityConfig config = new EntityConfig();
		assertTrue(config.goUnderChance() == 0.25 && config.goUnderDepths()[0] == 4 && config.goUnderDepths()[1] == 6
				&& config.goUnderDigSeconds == 0.4, "D-030 defaults");
		config.goUnderMinDepth = 1;
		config.goUnderMaxDepth = 40;
		config.goUnderChance = 3;
		assertTrue(config.goUnderDepths()[0] == GoUnder.MIN_DEPTH && config.goUnderDepths()[1] == GoUnder.MAX_DEPTH && config.goUnderChance() == 1.0,
				"bad values are not tamed");
	}
}

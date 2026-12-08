package com.forzacode.a1016_02.accident;


import com.forzacode.a1016_02.core.TrapType;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.level.block.Blocks;

/**
 * Game tests of the accident workstream (the trap tests live in {@link TrapGameTests}): the planner's one-per-player
 * and once-per-session rules, which deaths it claims, the cards, and saved data. The death marker and its cross are in
 * {@link CrossGameTests}, the rules with friends in {@link GroupGameTests}.
 */
public class AccidentGameTests extends CrossGameTests {
	@GameTest(structure = Yard.STRUCTURE, maxTicks = 40)
	public void plannerArmsOneAtATimeAndOncePerSession(GameTestHelper helper) {
		Yard y = lavaTunnel(helper);
		ServerLevel level = y.level;
		AccidentPlannerImpl planner = y.planner(Yard.NOBODY);
		ServerPlayer player = y.player;

		AccidentPlannerImpl.ArmResult first = planner.arm(player, Traps.LAVA_FLOOR, false);
		helper.assertTrue(first.armed() && first.trap() != null, "lava floor not armed: " + first.message());
		helper.assertTrue(y.data.armed().map(ArmedTrap::type).orElse("").equals("lava_floor"), "the armed trap was not saved");
		helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(10, 4, 8));
		helper.assertTrue(planner.arm(player, Traps.LAVA_WALL, true).status() == AccidentPlannerImpl.Status.BUSY, "two traps armed at once");

		// Which deaths it claims: the right damage, in the place, in the window.
		DamageSources damage = level.damageSources();
		player.snapTo(y.absVec(10.5, 4, 8.5), 0, 0);
		helper.assertTrue(planner.causedBy(player, damage.lava()), "a lava death in the pocket was not claimed");
		helper.assertTrue(planner.causedBy(player, damage.onFire()), "burning to death after the lava was not claimed");
		helper.assertFalse(planner.causedBy(player, damage.fall()), "a fall was claimed by the lava floor");
		helper.assertFalse(planner.causedBy(player, damage.drown()), "drowning was claimed by the lava floor");
		player.snapTo(y.absVec(10.5, 4, 8.5).add(60, 0, 0), 0, 0);
		helper.assertFalse(planner.causedBy(player, damage.lava()), "a lava death far away was claimed");
		player.snapTo(y.absVec(10.5, 4, 8.5), 0, 0);
		ArmedTrap set = y.data.armed().orElseThrow();
		y.data.setArmed(y.owner(), set.withPhase(ArmedTrap.Phase.SET, set.setAt() - 1));
		helper.assertFalse(planner.causedBy(player, damage.lava()), "a death after the window was claimed");
		y.data.setArmed(y.owner(), set);

		planner.disarm(level.getServer(), "test");
		helper.assertTrue(y.data.armed().isEmpty(), "disarm left the trap armed");
		helper.assertFalse(planner.causedBy(player, damage.lava()), "a death with nothing armed was claimed");
		helper.assertTrue(planner.arm(player, Traps.LAVA_WALL, false).status() == AccidentPlannerImpl.Status.SESSION,
				"a second trap was armed in the same session");
		helper.assertFalse(planner.arm(player, new TrapType("no_such_trap")), "an unknown trap was armed");
		y.succeedWithoutDrops();
	}

	/** AccidentPlanner.arm(player, type, center): the spots are looked for around the center, not the player. */
	@GameTest(structure = Yard.STRUCTURE, maxTicks = 40)
	public void plannerArmsAroundACenter(GameTestHelper helper) {
		Yard y = lavaTunnel(helper);
		AccidentPlannerImpl planner = y.planner(Yard.NOBODY);
		BlockPos tunnel = y.abs(3, 5, 8);
		y.player.snapTo(y.absVec(3.5, 5, 8.5).add(200, 0, 0), 90, 0);
		helper.assertTrue(planner.candidates(y.player, Traps.LAVA_FLOOR).isEmpty(), "a spot was found around a player far from the tunnel");
		helper.assertFalse(planner.candidates(y.player, Traps.LAVA_FLOOR, tunnel).isEmpty(), "no spot around the center");
		helper.assertTrue(planner.arm(y.player, new TrapType("lava_floor"), tunnel), "the trap was not armed around the center");
		helper.assertTrue(y.data.armed().map(t -> t.pos().closerThan(tunnel, 16)).orElse(false), "the trap is not near the center");
		helper.assertBlockNotPresent(Blocks.STONE, new BlockPos(10, 4, 8));
		y.succeedWithoutDrops();
	}

	@GameTest(structure = Yard.STRUCTURE, maxTicks = 40)
	public void plannerNeverArmsInView(GameTestHelper helper) {
		Yard y = lavaTunnel(helper);
		AccidentPlannerImpl planner = y.planner(Yard.EVERYONE);
		AccidentPlannerImpl.ArmResult result = planner.arm(y.player, Traps.LAVA_FLOOR, true);
		helper.assertTrue(result.status() == AccidentPlannerImpl.Status.IN_VIEW, "expected IN_VIEW, got " + result.status());
		helper.assertTrue(y.data.armed().isEmpty() && planner.sessionArms(y.owner()) == 0, "a refused arm counted");
		helper.assertBlockPresent(Blocks.STONE, new BlockPos(10, 4, 8));
		AccidentPlannerImpl.ArmResult none = planner.arm(y.player, Traps.BARE_WOOL, true);
		helper.assertTrue(none.status() == AccidentPlannerImpl.Status.NO_SPOT, "bare wool found a spot in a stone tunnel");
		helper.succeed();
	}

	@GameTest(structure = Yard.STRUCTURE, maxTicks = 40)
	public void liveTrapsArmAsAWatchAndExpire(GameTestHelper helper) {
		Yard y = new Yard(helper);
		y.fill(0, 0, 4, 20, 9, 12, Blocks.STONE);
		y.fill(1, 3, 8, 18, 4, 8, Blocks.AIR);
		y.fill(6, 6, 6, 10, 7, 10, Blocks.WATER);
		for (int x = 1; x <= 18; x++) {
			y.walk(x, 3, 8, RouteBook.UNDER);
		}
		AccidentPlannerImpl planner = y.planner(Yard.NOBODY);
		y.player.snapTo(y.absVec(2.5, 3, 8.5), 90, 0);
		AccidentPlannerImpl.ArmResult result = planner.arm(y.player, Traps.FLOODED_TUNNEL, false);
		helper.assertTrue(result.armed() && !result.trap().isSet(), "flooded tunnel should arm as a watch");
		helper.assertTrue(result.trap().until() > y.now(), "no watch window");
		for (int x = 6; x <= 10; x++) {
			helper.assertBlockPresent(Blocks.STONE, new BlockPos(x, 5, 8));
		}
		helper.assertFalse(planner.causedBy(y.player, y.level.damageSources().drown()), "a watch that never sprang claimed a death");
		// The watch runs out: the planner drops it.
		y.data.setArmed(y.owner(), result.trap().withPhase(ArmedTrap.Phase.WATCHING, y.now() - 1));
		planner.step(y.level.getServer(), y.data, y.cfg, y.now());
		helper.assertTrue(y.data.armed().isEmpty(), "an expired watch stayed armed");
		helper.succeed();
	}
}

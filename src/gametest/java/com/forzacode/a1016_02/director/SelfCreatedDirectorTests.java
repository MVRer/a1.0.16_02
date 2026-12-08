package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.DirectorTestSupport.card;
import static com.forzacode.a1016_02.director.DirectorTestSupport.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tempo;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.director.sc.PlaceMemory;
import com.forzacode.a1016_02.director.sc.Places;
import com.forzacode.a1016_02.director.sc.Sc01Config;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

/**
 * The self-created layer's director part (docs/SELF_CREATED.md, 01): places remember. The pure factor (radius,
 * dimension, decay, the cap, forgetting, the away factor), the trusted chunk (an hour of dwell, no place near its
 * centre, the debug trust), where a fire is remembered (the target's and a felt sharer's own spots, never a fake or a
 * forced fire), the brain's gate (Traces on, after the player's first hour, ambient and minor rates only), storage
 * (an old pacing loads with none), the section, the revert, the debug lines and the dry runs with the dread share
 * against the plain ones. Pure logic and its own memories; the live helpers are asked with a mock player only.
 */
public class SelfCreatedDirectorTests {
	static final ResourceKey<Level> OVERWORLD = Level.OVERWORLD;

	/** A hand-driven env with a position, a place factor and the live way of remembering places. */
	static final class PlaceEnv implements DirectorBrain.Env {
		Stage stage;
		double tension;
		double factor = 1;
		ResourceKey<Level> dimension = OVERWORLD;
		BlockPos pos;
		List<DirectorBrain.Sharer> sharers = List.of();
		final Sc01Config cfg = new Sc01Config();
		final List<String> fired = new ArrayList<>();
		int remembered;

		PlaceEnv(Stage stage, BlockPos pos) {
			this.stage = stage;
			this.pos = pos;
		}

		@Override
		public Stage stage() {
			return stage;
		}

		@Override
		public void setStage(Stage stage) {
			this.stage = stage;
		}

		@Override
		public double attention() {
			return 10;
		}

		@Override
		public double tension() {
			return tension;
		}

		@Override
		public void addTension(double delta, String reason) {
			tension = Math.max(0, Math.min(100, tension + delta));
		}

		@Override
		public boolean contextFits(CardInfo card) {
			return true;
		}

		@Override
		public FireResult fire(CardInfo card, boolean fake) {
			fired.add(card.id() + (fake ? " fake" : ""));
			return FireResult.FIRED;
		}

		@Override
		public List<DirectorBrain.Sharer> sharers() {
			return sharers;
		}

		@Override
		public Optional<FogSpell> fogSpell() {
			return Optional.empty();
		}

		@Override
		public double placeFactor() {
			return factor;
		}

		@Override
		public void remember(PacingMemory m, CardInfo card, DirectorBrain.Clock c, boolean felt) {
			remembered++;
			Places.remember(m.places(), dimension, pos, card, c.playTicks(), c.dayTicks(), cfg);
		}
	}

	static CardInfo minor(String id) {
		return card(id, Tier.MINOR, Stage.TRACES, false);
	}

	/** The live helpers: a fire is remembered where the player stands, the factor read there, the dwell sampled (layer on). */
	@GameTest
	public void theLiveHelpersRememberAndReadWhereThePlayerStands(GameTestHelper helper) {
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		player.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(1, 2, 1))), 0, 0);
		PacingMemory pacing = new PacingMemory();
		DirectorBrain.Clock clock = new DirectorBrain.Clock(5 * 72_000, com.forzacode.a1016_02.core.GameClock.dayTicks(helper.getLevel().getServer()));
		DirectorImpl.remember(player, pacing, minor("live"), clock);
		helper.assertTrue(pacing.places().places().size() == 1 && pacing.places().places().getFirst().pos().equals(player.blockPosition()),
				"not remembered where the player stands: " + pacing.places().places());
		double factor = DirectorImpl.placeFactor(helper.getLevel().getServer(), player, pacing);
		helper.assertTrue(factor > 1.0, "no factor where it happened: " + factor);
		DirectorImpl.sampleDwell(player, pacing, clock.playTicks(), rules(Tempo.SLOW_BURN, Signature.CROSS_ROW));
		helper.assertTrue(pacing.places().dwell().containsKey(PlaceMemory.Chunk.of(player.level().dimension(), player.blockPosition())), "no dwell sampled");
		helper.succeed();
	}

	/**
	 * 15 arms now and plays later: nothing is remembered when it arms; the trace that plays it is where it happened,
	 * remembered once for the player it was armed for (the nearest of those it waits for), never for another cause.
	 */
	@GameTest
	public void anArmedCardIsRememberedWhereItsTracePlays(GameTestHelper helper) {
		DirectorImpl director = DirectorInit.director();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		BlockPos hole = helper.absolutePos(new BlockPos(2, 1, 2));
		player.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(hole.offset(6, 1, 0)), 0, 0);
		PacingMemory pacing = new PacingMemory();
		CardInfo card = DirectorTestSupport.registryDeck().stream().filter(c -> c.id().equals("sc_15")).findFirst().orElseThrow();
		director.awaitTrace(player.getUUID(), pacing, card);
		net.minecraft.core.GlobalPos at = net.minecraft.core.GlobalPos.of(helper.getLevel().dimension(), hole);
		com.forzacode.a1016_02.core.TraceLedger.Entry other = new com.forzacode.a1016_02.core.TraceLedger.Entry(
				com.forzacode.a1016_02.core.TraceLedger.Kind.REMOVE, "accident:sc15/dependent", 0, at, Optional.empty(), Optional.empty(), Optional.empty(),
				Optional.empty(), -1, -1);
		com.forzacode.a1016_02.core.TraceLedger.Entry played = new com.forzacode.a1016_02.core.TraceLedger.Entry(
				com.forzacode.a1016_02.core.TraceLedger.Kind.REMOVE, Places.AT_TRACE.get("sc_15"), 0, at, Optional.empty(), Optional.empty(), Optional.empty(),
				Optional.empty(), -1, -1);
		helper.assertFalse(director.onTraced(helper.getLevel(), other, List.of(player)) || !pacing.places().places().isEmpty(), "another cause was remembered");
		helper.assertTrue(director.onTraced(helper.getLevel(), played, List.of(player)), "the trace that played it was not remembered");
		helper.assertTrue(pacing.places().places().size() == 1 && pacing.places().places().getFirst().pos().equals(hole)
				&& pacing.places().places().getFirst().tier() == Tier.MINOR, "not remembered at the hole: " + pacing.places().places());
		helper.assertFalse(director.onTraced(helper.getLevel(), played, List.of(player)), "remembered twice");
		helper.succeed();
	}
}

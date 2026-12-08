package com.forzacode.a1016_02.accident;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.testing.Mc;
import com.mojang.serialization.Lifecycle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link AccidentGameTests} (no world needed). */
class AccidentGameTestsUnit {
	@Test
	void realServicesAndCardsAreInstalled() {
		Mc.mod();
		assertTrue(Services.accidents() instanceof AccidentPlannerImpl, "the real planner is not installed");
		assertTrue(Services.deaths() instanceof DeathMarkerImpl, "the real death marker is not installed");
		assertTrue(Traps.ALL.size() == 23, "13 accidents, 4 lures, the zombie's sword, 3 bridges and the layer's 2, got " + Traps.ALL.size());
		for (TrapKind trap : Traps.ALL) {
			assertTrue(trap.blocked() == null || trap.blocked().contains("MobTamper"), trap.id() + " is still blocked: " + trap.blocked());
		}
		for (TrapKind trap : Traps.ALL) {
			EventCard card = CardRegistry.get(Traps.cardId(trap)).orElse(null);
			assertTrue(card != null, "no card for " + trap.id());
			assertTrue(card.tier() == Tier.MAJOR && card.earliestStage() == Stage.PROXIMITY && card.tags().contains(CardTag.ACCIDENT) && !card.hasFake(),
					"card " + card.id() + " is not a MAJOR ACCIDENT from Proximity");
		}
	}

	@Test
	void causeWords() {
		DamageSources damage = damageSources();
		assertTrue(DeathCauses.word(damage.fall(), null).equals("fell"), "fall");
		assertTrue(DeathCauses.word(damage.lava(), null).equals("lava"), "lava");
		assertTrue(DeathCauses.word(damage.drown(), null).equals("drowned"), "drown");
		assertTrue(DeathCauses.word(damage.inWall(), null).equals("suffocated"), "in wall");
		assertTrue(DeathCauses.word(damage.freeze(), null).equals("froze"), "freeze");
		assertTrue(DeathCauses.word(damage.onFire(), null).equals("burned"), "fire");
		assertTrue(DeathCauses.word(damage.generic(), Traps.DARK_CORNER).equals("dark"), "trap fallback");
	}

	/** The damage sources a level has (level.damageSources()): the vanilla damage types, no server. */
	private static DamageSources damageSources() {
		MappedRegistry<DamageType> types = new MappedRegistry<>(Registries.DAMAGE_TYPE, Lifecycle.stable());
		Mc.registries().lookupOrThrow(Registries.DAMAGE_TYPE).listElements()
				.forEach(holder -> types.register(holder.key(), holder.value(), RegistrationInfo.BUILT_IN));
		return new DamageSources(new RegistryAccess.ImmutableRegistryAccess(List.of(types)));
	}

	@Test
	void savedDataRoundTrips() {
		RegistryOps<Tag> ops = Mc.nbtOps();
		AccidentData data = new AccidentData();
		UUID alex = UUID.fromString("00000000-0000-0000-0000-0000000a1e01");
		UUID sam = UUID.fromString("00000000-0000-0000-0000-00000005a301");
		BlockPos pos = new BlockPos(10, 64, -20);
		data.routes(alex).record(Level.OVERWORLD, pos, 3, RouteBook.UNDER | RouteBook.LADDER, 0, 100, 10);
		data.routes(alex).record(Level.OVERWORLD, pos, 4, RouteBook.WATER, 500, 100, 10);
		data.routes(alex).record(Level.OVERWORLD, pos.east(), 4, 0, 500, 100, 10);
		data.routes(sam).record(Level.OVERWORLD, pos.west(9), 4, 0, 500, 100, 10);
		ArmedTrap corner = new ArmedTrap("dark_corner", Level.OVERWORLD, pos, List.of(pos.north()),
				List.of(new ArmedTrap.SavedBlock(pos.north(), Blocks.TORCH.defaultBlockState())), Optional.of(pos.east()),
				List.of(UUID.fromString("00000000-0000-0000-0000-00000000a016")), ArmedTrap.Phase.SET, 5, 6, 700, 22500, pos.offset(-3, -3, -3),
				pos.offset(3, 3, 3), "one torch a block off", 2).withLit(java.util.Set.of(pos, pos.above(), pos.west(3)));
		ArmedTrap floor = new ArmedTrap("lava_floor", Level.OVERWORLD, pos.west(60), List.of(pos.west(60)), List.of(), Optional.empty(), List.of(),
				ArmedTrap.Phase.SET, 7, 7, 900, ArmedTrap.NO_CLOCK, pos.west(65), pos.west(55), "a pocket", 0);
		data.setArmed(alex, corner);
		data.setArmed(sam, floor);
		data.addRestoring(corner.withClue("waiting"));
		GlobalPos death = GlobalPos.of(Level.OVERWORLD, pos);
		data.addCross(new AccidentData.PendingCross(death, "fell", 4, 1, Optional.of(sam)));
		data.addBuilt(new AccidentData.BuiltCross(death, GlobalPos.of(Level.OVERWORLD, pos.east(2)), java.util.Set.of(pos.east(2), pos.east(2).above()),
				Optional.of(alex), true));
		data.setCairn(alex, GlobalPos.of(Level.OVERWORLD, pos.south(40)));
		data.addCairnVisit(alex);
		data.log("a line");
		Tag saved = AccidentData.CODEC.encodeStart(ops, data).getOrThrow();
		AccidentData loaded = AccidentData.CODEC.parse(ops, saved).getOrThrow();
		assertTrue(loaded.traps().equals(data.traps()) && List.copyOf(loaded.traps().keySet()).equals(List.of(alex, sam)),
				"armed traps did not round-trip with their players and order: " + loaded.traps());
		assertTrue(loaded.armed().equals(Optional.of(floor)), "the newest trap is not the last armed");
		assertTrue(loaded.restoring().equals(data.restoring()), "the corner waiting for its torches");
		assertTrue(loaded.crosses().equals(data.crosses()) && loaded.built().equals(data.built()), "crosses");
		assertTrue(loaded.crossFor(death).equals(Optional.of(GlobalPos.of(Level.OVERWORLD, pos.east(2)))), "a built cross's death");
		assertTrue(loaded.personal(alex).cairnVisits() == 1 && loaded.personal(alex).cairn().equals(data.personal(alex).cairn())
				&& loaded.personal(sam).cairn().isEmpty(), "cairn");
		RouteBook.Point point = loaded.routes(alex).get(Level.OVERWORLD, pos);
		assertTrue(point != null && point.passes == 2 && point.firstDay == 3 && point.lastDay == 4 && point.has(RouteBook.WATER) && point.has(RouteBook.LADDER),
				"route point did not round-trip");
		assertTrue(loaded.routes(alex).near(Level.OVERWORLD, pos, 2, 10).size() == 2, "route index not rebuilt");
		assertTrue(loaded.routes(sam).size(Level.OVERWORLD) == 1 && !loaded.routes(sam).contains(Level.OVERWORLD, pos), "routes are not kept apart");
		assertTrue(loaded.history().equals(List.of("a line")) && !loaded.hasLegacy(), "history");
	}

	@Test
	void routeBookKeepsTheMostRecentlyWalked() {
		Mc.boot();
		RouteBook book = new RouteBook();
		for (int i = 0; i < 12; i++) {
			book.record(Level.OVERWORLD, new BlockPos(i, 70, 0), 0, 0, i, 100, 10);
		}
		assertTrue(book.size(Level.OVERWORLD) == 10, "cap not kept");
		assertFalse(book.contains(Level.OVERWORLD, new BlockPos(0, 70, 0)), "the oldest spot was kept");
		assertTrue(book.contains(Level.OVERWORLD, new BlockPos(11, 70, 0)), "the newest spot was dropped");
		book.record(Level.OVERWORLD, new BlockPos(5, 70, 0), 1, 0, 50, 100, 10);
		assertTrue(book.get(Level.OVERWORLD, new BlockPos(5, 70, 0)).passes == 1, "a quick return counted as a new pass");
		book.record(Level.OVERWORLD, new BlockPos(5, 70, 0), 1, 0, 400, 100, 10);
		assertTrue(book.get(Level.OVERWORLD, new BlockPos(5, 70, 0)).passes == 2, "a later return was not a new pass");
		List<RouteBook.Spot> near = book.near(Level.OVERWORLD, new BlockPos(6, 70, 0), 3, 100);
		assertTrue(near.size() == 7 && near.get(0).pos().equals(new BlockPos(6, 70, 0)), "near() is not nearest first");
	}
}

package com.forzacode.a1016_02.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.testing.Mc;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

/** Unit tests moved down from {@link SelfCreatedCoreTests} (no world needed). */
class SelfCreatedCoreTestsUnit {
	/** The record's codecs keep every field; the constructor keeps it sane. */
	@Test
	void fogPlaceCodecsRoundTrip() {
		Mc.boot();
		FogPlace place = SelfCreatedCoreTests.place(new Vec3(120.5, 70.0, -33.25), 40.0F, 0.45F, 5 * SelfCreatedCoreTests.DAY + 100, 7 * SelfCreatedCoreTests.DAY + 100, 1200, 1200);
		Tag tag = FogPlace.CODEC.encodeStart(NbtOps.INSTANCE, place).getOrThrow();
		assertTrue(FogPlace.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow().equals(place), "the save codec lost something");
		assertTrue(SelfCreatedCoreTests.roundTrip(FogPlace.STREAM_CODEC, place).equals(place), "the stream codec lost something");
		FogPlace nether = new FogPlace(Level.NETHER, Vec3.ZERO, 8.0F, 1.0F, 0L, 10L, 0, 0);
		assertTrue(SelfCreatedCoreTests.roundTrip(FogPlace.STREAM_CODEC, nether).equals(nether), "the dimension did not travel");

		FogPlace odd = new FogPlace(null, new Vec3(Double.NaN, 0.0, 0.0), Float.NaN, Float.NaN, 500L, 100L, -5, -5);
		assertTrue(odd.dimension() == Level.OVERWORLD && odd.radius() == 0.0F && odd.level() == 0.0F && odd.untilClock() == 500L
				&& odd.rampTicks() == 0 && odd.fadeTicks() == 0, "not made sane: " + odd);
		assertTrue(new FogPlace(Level.OVERWORLD, Vec3.ZERO, 10.0F, 3.0F, 0L, 10L, 0, 0).level() == 1.0F, "a level over 1 kept");
	}

	/** Nothing outside its time or radius or in another dimension; full at the center; continuous everywhere. */
	@Test
	void fogPlaceAmountIsZeroOutsideItsTimeAndRadius() {
		Mc.boot();
		Vec3 c = new Vec3(0.0, 64.0, 0.0);
		FogPlace p = SelfCreatedCoreTests.place(c, 40.0F, 0.5F, 1000L, 50_000L, 1200, 1200);
		assertTrue(p.amount(c, Level.OVERWORLD, 999L) == 0.0 && p.amount(c, Level.OVERWORLD, 50_000L) == 0.0, "fog outside its time");
		assertTrue(p.amount(c, Level.OVERWORLD, 1000L) == 0.0, "the ease in does not start at 0");
		assertTrue(p.amount(c, Level.OVERWORLD, 10_000L) == 0.5, "not full at the center: " + p.amount(c, Level.OVERWORLD, 10_000L));
		assertTrue(p.amount(c.add(0.0, 200.0, 0.0), Level.OVERWORLD, 10_000L) == 0.5, "height counted");
		assertTrue(p.amount(c.add(40.0, 0.0, 0.0), Level.OVERWORLD, 10_000L) == 0.0 && p.amount(c.add(30.0, 0.0, 30.0), Level.OVERWORLD, 10_000L) == 0.0,
				"fog at or past the radius");
		assertTrue(p.amount(c, Level.NETHER, 10_000L) == 0.0, "fog in another dimension");
		double inner = p.amount(c.add(10.0, 0.0, 0.0), Level.OVERWORLD, 10_000L);
		double outer = p.amount(c.add(30.0, 0.0, 0.0), Level.OVERWORLD, 10_000L);
		assertTrue(inner > outer && outer > 0.0, "it does not thin toward the edge: " + inner + " " + outer);
		// Continuous: small steps in space and time give small changes, the edge and both ends included.
		double worst = 0.0;
		for (double d = 0.0; d <= 41.0; d += 0.05) {
			worst = Math.max(worst, Math.abs(p.amount(c.add(d + 0.05, 0.0, 0.0), Level.OVERWORLD, 10_000L) - p.amount(c.add(d, 0.0, 0.0), Level.OVERWORLD, 10_000L)));
		}
		for (double t = 900.0; t <= 50_100.0; t += 1.0) {
			worst = Math.max(worst, Math.abs(p.amount(c, Level.OVERWORLD, t + 1.0) - p.amount(c, Level.OVERWORLD, t)));
		}
		assertTrue(worst < 0.01, "a pop of " + worst);
		// Ended early with its fade: the same fog at that tick, gone a fade later.
		FogPlace early = p.endedEarly(20_000L);
		assertTrue(early.amount(c, Level.OVERWORLD, 20_000L) == p.amount(c, Level.OVERWORLD, 20_000L) && early.untilClock() == 21_200L
				&& early.amount(c, Level.OVERWORLD, 21_200L) == 0.0, "ending early popped or lasted: " + early);
		assertTrue(p.endedEarly(49_500L).equals(p), "ending early made it last longer");
	}

	/** Places combine as 1 - Π(1 - a); with none the weather and the fog end are bit for bit what they were. */
	@Test
	void fogPlacesCombineAndNoneChangesNothing() {
		Mc.boot();
		Vec3 at = new Vec3(5.0, 64.0, 0.0);
		FogPlace a = SelfCreatedCoreTests.place(new Vec3(0.0, 64.0, 0.0), 40.0F, 0.45F, 0L, 100_000L, 0, 0);
		FogPlace b = SelfCreatedCoreTests.place(new Vec3(20.0, 64.0, 0.0), 30.0F, 0.6F, 0L, 100_000L, 0, 0);
		double amountA = a.amount(at, Level.OVERWORLD, 500.0);
		double amountB = b.amount(at, Level.OVERWORLD, 500.0);
		double both = FogLimits.placeAmount(List.of(a, b), Level.OVERWORLD, at, 500.0);
		assertTrue(Math.abs(both - (1.0 - (1.0 - amountA) * (1.0 - amountB))) < 1.0E-12 && both > Math.max(amountA, amountB), "two places: " + both);
		assertTrue(FogLimits.placeAmount(List.of(a), Level.OVERWORLD, at, 500.0) == amountA, "one place is not itself");
		assertTrue(FogLimits.placeAmount(List.of(), Level.OVERWORLD, at, 500.0) == 0.0
				&& FogLimits.placeAmount(List.of(a, b), Level.NETHER, at, 500.0) == 0.0, "fog from no place");
		for (double spell : new double[] {0.0, 0.123456789, 0.45, 0.8, 1.0}) {
			for (double sky : new double[] {0.0, 0.5, 1.0}) {
				double before = spell > 0.0 ? spell * sky : spell;
				assertTrue(FogLimits.weatherAmount(spell, 0.0, sky) == before, "without places the weather changed: " + spell + " " + sky);
				FogLimits.Result old = FogLimits.of(12, 10, 0.3F, 14_000L, FogLimits.Shape.DEFAULT, before);
				FogLimits.Result now = FogLimits.of(12, 10, 0.3F, 14_000L, FogLimits.Shape.DEFAULT, FogLimits.weatherAmount(spell, 0.0, sky));
				assertTrue(old.equals(now), "the fog end changed without places");
			}
		}
		assertTrue(FogLimits.weatherAmount(0.0, 0.5, 0.0) == 0.0 && FogLimits.weatherAmount(0.0, 0.5, 1.0) == 0.5, "a place is not weather");
	}

	/** A v1.3 state loads with no places, none are written without places, a bad list loads as none, places round-trip. */
	@Test
	void aV13StateLoadsWithNoFogPlaces() {
		Mc.boot();
		RegistryOps<Tag> ops = Mc.nbtOps();
		HerobrineState state = new HerobrineState();
		state.reroll(7L, 8L);
		state.setEffects(new HerobrineState.Effects(true, 0.4F));
		CompoundTag encoded = (CompoundTag) HerobrineState.CODEC.encodeStart(ops, state).getOrThrow();
		assertFalse(encoded.getCompoundOrEmpty("effects").contains("fogPlaces"), "effects without places wrote fogPlaces");
		HerobrineState v13 = HerobrineState.CODEC.parse(ops, encoded).getOrThrow();
		assertTrue(v13.effects().fogPlaces().isEmpty() && v13.effects().musicOff(), "a v1.3 state: " + v13.effects());

		FogPlace place = SelfCreatedCoreTests.place(new Vec3(1.0, 2.0, 3.0), 40.0F, 0.45F, 100L, 30_000L, 1200, 1200);
		FogSpell spell = new FogSpell(3 * SelfCreatedCoreTests.DAY + 11_500, 4 * SelfCreatedCoreTests.DAY + 5_500, 0.55F, true);
		state.setEffects(state.effects().withFogSpell(Optional.of(spell)).withFogPlaces(List.of(place)));
		CompoundTag withPlaces = (CompoundTag) HerobrineState.CODEC.encodeStart(ops, state).getOrThrow();
		HerobrineState loaded = HerobrineState.CODEC.parse(ops, withPlaces).getOrThrow();
		assertTrue(loaded.effects().equals(new HerobrineState.Effects(true, 0.4F, Optional.of(spell), List.of(place))), "round trip " + loaded.effects());
		assertTrue(loaded.effects().withFogSpell(Optional.empty()).fogPlaces().equals(List.of(place)), "a new spell dropped the places");

		CompoundTag broken = withPlaces.copy();
		CompoundTag effects = broken.getCompoundOrEmpty("effects");
		ListTag bad = new ListTag();
		bad.add(StringTag.valueOf("not a place"));
		effects.put("fogPlaces", bad);
		broken.put("effects", effects);
		HerobrineState survived = HerobrineState.CODEC.parse(ops, broken).getOrThrow();
		assertTrue(survived.effects().fogPlaces().isEmpty() && survived.effects().fogSpell().equals(Optional.of(spell)), "a bad list broke the state");

		List<FogPlace> many = new ArrayList<>();
		for (int i = 0; i < ClientEffects.FOG_PLACES_MAX + 3; i++) {
			many.add(SelfCreatedCoreTests.place(new Vec3(i, 0, 0), 10.0F, 0.5F, i, 100_000L, 0, 0));
		}
		List<FogPlace> kept = state.effects().withFogPlaces(many).fogPlaces();
		assertTrue(kept.size() == ClientEffects.FOG_PLACES_MAX && kept.getFirst().equals(many.get(3)), "not the newest 16 kept");
	}

	/** The places payload and the join payload carry every place; the old Sync constructors carry none. */
	@Test
	void fogPlacesTravelInTheirPayloadAndOnJoin() {
		Mc.boot();
		FogPlace a = SelfCreatedCoreTests.place(new Vec3(1.0, 2.0, 3.0), 40.0F, 0.45F, 100L, 30_000L, 1200, 1200);
		FogPlace b = new FogPlace(Level.OVERWORLD, new Vec3(-9.5, 70.0, 12.0), 25.0F, 0.6F, 2_000L, 90_000L, 0, 600);
		ClientEffects.FogPlaces payload = SelfCreatedCoreTests.roundTrip(ClientEffects.FogPlaces.CODEC, new ClientEffects.FogPlaces(List.of(a, b)));
		assertTrue(payload.places().equals(List.of(a, b)), "the places payload: " + payload);
		assertTrue(SelfCreatedCoreTests.roundTrip(ClientEffects.FogPlaces.CODEC, new ClientEffects.FogPlaces(List.of())).places().isEmpty(), "none");

		FogSpell spell = new FogSpell(11_500L, 23_500L, 0.5F, false);
		HerobrineState.Effects effects = new HerobrineState.Effects(true, 0.3F, Optional.of(spell), List.of(a, b));
		ClientEffects.Sync join = SelfCreatedCoreTests.roundTrip(ClientEffects.Sync.CODEC, ClientEffects.syncPayload(effects));
		assertTrue(join.equals(new ClientEffects.Sync(true, 0.3F, Optional.of(spell), List.of(a, b))), "the join payload: " + join);
		assertTrue(new ClientEffects.Sync(true, 0.3F).fogPlaces().isEmpty() && new ClientEffects.Sync(true, 0.3F, Optional.of(spell)).fogPlaces().isEmpty(),
				"an old constructor carried places");
	}
}

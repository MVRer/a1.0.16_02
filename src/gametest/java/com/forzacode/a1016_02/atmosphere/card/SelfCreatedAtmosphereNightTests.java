package com.forzacode.a1016_02.atmosphere.card;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;

import com.forzacode.a1016_02.atmosphere.AtmosphereData;
import com.forzacode.a1016_02.atmosphere.mob.MobTamperImpl;
import com.forzacode.a1016_02.atmosphere.sc.EmptyNight;
import com.forzacode.a1016_02.core.FireContext;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.FogSpell;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Pacing;
import com.forzacode.a1016_02.core.PlayerWatch;
import com.forzacode.a1016_02.core.Services;
import com.forzacode.a1016_02.core.SoundCues;
import com.forzacode.a1016_02.core.TraceLedger;
import com.forzacode.a1016_02.core.TraceService;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.MoonPhase;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The layer's atmosphere part (docs/SELF_CREATED.md), half one: the cards and sections, 04's night (the roll, the
 * windows, the undo, the spawns, the spawners, the quiet, the save and the payload, the switch), 07's names and the fog
 * places on the client. Every test brings its own players ({@link Watched}: mock players never join the server), sounds
 * ({@link Ears}), view rule ({@link #seenBy}) and clocks, and puts back anything live it touched within its own tick.
 * {@link SelfCreatedAtmosphereTests} extends this (05 and 06).
 */
public class SelfCreatedAtmosphereNightTests {
	static final String YARD = "a1016_02:accident/yard";
	static final int SET_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
	static final long DAY = 24_000L;

	/** A test's own online players and state; nobody's participation is reported anywhere. */
	static final class Watched implements PlayerWatch.Source {
		final List<ServerPlayer> online = new ArrayList<>();
		final HerobrineState state = new HerobrineState();
		final PlayerWatch watch = new PlayerWatch(this);

		Watched(ServerPlayer... players) {
			online.addAll(List.of(players));
		}

		@Override
		public List<ServerPlayer> online(MinecraftServer server) {
			return online;
		}

		@Override
		public HerobrineState state(MinecraftServer server) {
			return state;
		}

		@Override
		public void participation(MinecraftServer server, UUID player, boolean participating) {
		}
	}

	/** One sound: on which tick of the test's clock, what, where, how loud, and who heard it. */
	record Heard(long tick, SoundEvent sound, SoundSource source, Vec3 pos, float volume, float pitch, List<UUID> hearers) {
	}

	/** A sound sink on the test's own clock that hears among the test's players by core's range rule. */
	static final class Ears implements SoundOut {
		final List<ServerPlayer> candidates = new ArrayList<>();
		final List<Heard> log = new ArrayList<>();
		long tick;

		Ears(ServerPlayer... candidates) {
			this.candidates.addAll(List.of(candidates));
		}

		@Override
		public List<ServerPlayer> play(ServerLevel level, Holder<SoundEvent> sound, SoundSource source, Vec3 pos, float volume, float pitch) {
			List<ServerPlayer> hearers = SoundCues.hearers(level, candidates, pos, volume);
			log.add(new Heard(tick, sound.value(), source, pos, volume, pitch, hearers.stream().map(ServerPlayer::getUUID).toList()));
			return hearers;
		}
	}

	static ServerPlayer at(GameTestHelper helper, Vec3 relative, float yaw) {
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		move(helper, player, relative, yaw);
		player.setOnGround(true);
		return player;
	}

	/** Puts the player there, looking along {@code yaw} (0: south, +Z; 180: north): the view vector follows the head. */
	static void move(GameTestHelper helper, ServerPlayer player, Vec3 relative, float yaw) {
		Vec3 pos = helper.absoluteVec(relative);
		player.snapTo(pos.x, pos.y, pos.z, yaw, 0.0F);
		player.setYHeadRot(yaw);
	}

	/** The live view rule's geometry over these players' own viewpoints. */
	static BiPredicate<ServerLevel, AABB> seenBy(ServerPlayer... players) {
		Pacing pacing = ModConfig.pacing();
		return (level, box) -> {
			List<TraceService.Viewer> viewers = new ArrayList<>();
			for (ServerPlayer player : players) {
				viewers.add(TraceService.Viewer.of(player, 10));
			}
			return TraceService.isOutOfView(level, box, viewers, pacing.viewNearBlocks, pacing.viewConeDegrees);
		};
	}

	static void floor(GameTestHelper helper, Block block) {
		for (int x = 0; x < 24; x++) {
			for (int z = 0; z < 24; z++) {
				helper.setBlock(x, 0, z, block);
			}
		}
	}

	static void home(ServerPlayer player, BlockPos absolute) {
		player.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(player.level().dimension(), absolute, 0, 0), false), false);
	}

	static <T> T roundTrip(net.minecraft.network.codec.StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		try {
			codec.encode(buf, value);
			return codec.decode(buf);
		} finally {
			buf.release();
		}
	}

	// --- the cards and the sections ---

	// --- 04 ---

	/** The windows: the moon is new from 11000 to 1000 the next day (below the horizon at both ends), the quiet from 12000 to 23500. */
	@GameTest
	public void theNightsWindowsHoldTheMoonFromBeforeItRisesToAfterItSets(GameTestHelper helper) {
		EmptyNight.Window sky = EmptyNight.sky(5);
		EmptyNight.Window quiet = EmptyNight.quiet(5);
		helper.assertTrue(sky.from() == 5 * DAY + 11_000 && sky.until() == 6 * DAY + 1_000 && quiet.from() == 5 * DAY + 12_000 && quiet.until() == 5 * DAY + 23_500,
				"the windows: " + sky + " " + quiet);
		Optional<EmptyNight.Window> w = Optional.of(sky);
		helper.assertTrue(EmptyNight.moonFor(5 * DAY + 10_999, w, MoonPhase.FULL_MOON) == MoonPhase.FULL_MOON
				&& EmptyNight.moonFor(5 * DAY + 11_000, w, MoonPhase.FULL_MOON) == MoonPhase.NEW_MOON
				&& EmptyNight.moonFor(5 * DAY + 18_000, w, MoonPhase.WANING_GIBBOUS) == MoonPhase.NEW_MOON
				&& EmptyNight.moonFor(6 * DAY + 999, w, MoonPhase.THIRD_QUARTER) == MoonPhase.NEW_MOON
				&& EmptyNight.moonFor(6 * DAY + 1_000, w, MoonPhase.THIRD_QUARTER) == MoonPhase.THIRD_QUARTER
				&& EmptyNight.moonFor(5 * DAY + 18_000, Optional.empty(), MoonPhase.FULL_MOON) == MoonPhase.FULL_MOON, "the moon drawn");
		// Vanilla's default timeline: one phase a day, full on day 0; the next night is one phase on.
		helper.assertTrue(EmptyNight.defaultPhase(0) == MoonPhase.FULL_MOON && EmptyNight.defaultPhase(1) == MoonPhase.WANING_GIBBOUS
				&& EmptyNight.defaultPhase(7) == MoonPhase.WAXING_GIBBOUS && EmptyNight.defaultPhase(8) == MoonPhase.FULL_MOON
				&& EmptyNight.defaultPhase(-1) == MoonPhase.WAXING_GIBBOUS, "the default phases");
		helper.assertTrue(helper.getLevel().environmentAttributes().getDimensionValue(net.minecraft.world.attribute.EnvironmentAttributes.MOON_PHASE)
				== EmptyNight.defaultPhase(Math.floorDiv(helper.getLevel().getDefaultClockTime(), DAY)), "the live phase is not the default timeline's");
		// A fog spell over 13000 to 23000 of the night rules it out; a fog day or a morning carry-over does not.
		helper.assertTrue(EmptyNight.fogOver(Optional.of(new FogSpell(5 * DAY + 11_500, 5 * DAY + 23_500, 0.5F, false)), 5)
				&& !EmptyNight.fogOver(Optional.of(new FogSpell(4 * DAY + 23_000, 5 * DAY + 11_500, 0.5F, false)), 5)
				&& !EmptyNight.fogOver(Optional.of(new FogSpell(4 * DAY + 11_500, 5 * DAY + 5_500, 0.5F, false)), 5)
				&& !EmptyNight.fogOver(Optional.empty(), 5), "the fog rule");
		helper.succeed();
	}

	/** In its quiet window no natural monster spawns within 96 (horizontal) of a participant; animals, spawners and far spots are vanilla's. */
	@GameTest(structure = YARD)
	public void theNightRefusesNaturalMonsterSpawnsNearParticipantsOnly(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		helper.setBlock(5, 0, 5, Blocks.STONE);
		BlockPos pos = helper.absolutePos(new BlockPos(5, 1, 5));
		long now = level.getDefaultClockTime();
		Vec3 near = Vec3.atCenterOf(pos).add(60, 0, 60);
		EmptyNight.Snapshot on = new EmptyNight.Snapshot(Optional.of(new EmptyNight.Window(now - 100, now + 10_000)), List.of(near), 96);
		// Pure: the rule.
		helper.assertTrue(EmptyNight.refuses(on, EntityTypes.ZOMBIE, EntitySpawnReason.NATURAL, Level.OVERWORLD, now, pos.getX(), pos.getZ()), "a zombie near");
		helper.assertTrue(!EmptyNight.refuses(on, EntityTypes.COW, EntitySpawnReason.NATURAL, Level.OVERWORLD, now, pos.getX(), pos.getZ()), "a cow refused");
		helper.assertTrue(!EmptyNight.refuses(on, EntityTypes.ZOMBIE, EntitySpawnReason.SPAWNER, Level.OVERWORLD, now, pos.getX(), pos.getZ()), "a spawner refused");
		helper.assertTrue(!EmptyNight.refuses(on, EntityTypes.ZOMBIE, EntitySpawnReason.NATURAL, Level.NETHER, now, pos.getX(), pos.getZ()), "the Nether");
		helper.assertTrue(!EmptyNight.refuses(on, EntityTypes.ZOMBIE, EntitySpawnReason.NATURAL, Level.OVERWORLD, now + 10_000, pos.getX(), pos.getZ()),
				"after the window");
		helper.assertTrue(!EmptyNight.refuses(on, EntityTypes.ZOMBIE, EntitySpawnReason.NATURAL, Level.OVERWORLD, now, pos.getX() + 200, pos.getZ()),
				"200 blocks from everyone");
		helper.assertTrue(EmptyNight.refuses(on, EntityTypes.SKELETON, EntitySpawnReason.NATURAL, Level.OVERWORLD, now, near.x + 90, near.z + 30)
				&& !EmptyNight.refuses(on, EntityTypes.SKELETON, EntitySpawnReason.NATURAL, Level.OVERWORLD, now, near.x + 90, near.z + 40),
				"the radius is horizontal 96");
		// Live, through the spawn rules mixin (the dragon's rule is only the ground, no light, so vanilla allows it here unless peaceful).
		EmptyNight.Snapshot before = EmptyNight.snapshot();
		try {
			EmptyNight.snapshot(EmptyNight.Snapshot.NONE);
			boolean vanilla = SpawnPlacements.checkSpawnRules(EntityTypes.ENDER_DRAGON, level, EntitySpawnReason.NATURAL, pos, level.getRandom());
			boolean vanillaSpawner = SpawnPlacements.checkSpawnRules(EntityTypes.ENDER_DRAGON, level, EntitySpawnReason.SPAWNER, pos, level.getRandom());
			helper.assertTrue(vanilla || level.getDifficulty() == Difficulty.PEACEFUL, "vanilla refuses a dragon on stone");
			EmptyNight.snapshot(on);
			helper.assertFalse(SpawnPlacements.checkSpawnRules(EntityTypes.ENDER_DRAGON, level, EntitySpawnReason.NATURAL, pos, level.getRandom()),
					"a natural monster spawn went ahead on the night");
			helper.assertTrue(SpawnPlacements.checkSpawnRules(EntityTypes.ENDER_DRAGON, level, EntitySpawnReason.SPAWNER, pos, level.getRandom()) == vanillaSpawner,
					"a spawner's spawn was refused");
			EmptyNight.snapshot(new EmptyNight.Snapshot(Optional.of(new EmptyNight.Window(now + 100, now + 10_000)), List.of(near), 96));
			helper.assertTrue(SpawnPlacements.checkSpawnRules(EntityTypes.ENDER_DRAGON, level, EntitySpawnReason.NATURAL, pos, level.getRandom()) == vanilla,
					"refused before the window");
		} finally {
			EmptyNight.snapshot(before);
		}
		helper.succeed();
	}

	/** In its quiet window the phantom spawner does not run in the overworld (its own timer stands still); outside it, vanilla's. */
	@GameTest
	public void theNightHoldsThePhantomSpawner(GameTestHelper helper) throws ReflectiveOperationException {
		ServerLevel level = helper.getLevel();
		long now = level.getDefaultClockTime();
		Field nextTick = PhantomSpawner.class.getDeclaredField("nextTick");
		nextTick.setAccessible(true);
		EmptyNight.Snapshot before = EmptyNight.snapshot();
		try {
			EmptyNight.snapshot(new EmptyNight.Snapshot(Optional.of(new EmptyNight.Window(now - 100, now + 10_000)), List.of(), 96));
			helper.assertTrue(EmptyNight.holdsSpawner(level), "the overworld's spawners are not held in the window");
			PhantomSpawner held = new PhantomSpawner();
			nextTick.setInt(held, 0);
			held.tick(level, true);
			helper.assertTrue(nextTick.getInt(held) == 0, "the phantom spawner ran on the night");
			EmptyNight.snapshot(EmptyNight.Snapshot.NONE);
			helper.assertFalse(EmptyNight.holdsSpawner(level), "held without a night");
			PhantomSpawner free = new PhantomSpawner();
			nextTick.setInt(free, 0);
			free.tick(level, true);
			boolean rule = level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_PHANTOMS);
			helper.assertTrue(!rule || nextTick.getInt(free) > 0, "the phantom spawner did not run without a night");
		} finally {
			EmptyNight.snapshot(before);
		}
		helper.succeed();
	}

	/** The quiet: animals within the radius of a player are silenced (for the time given), monsters and farther animals never. */
	@GameTest(structure = YARD)
	public void theNightQuietsAnimalsNearPlayersButNeverMonsters(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerLevel level = helper.getLevel();
		ServerPlayer player = at(helper, new Vec3(2.5, 1, 2.5), 0);
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(4, 1, 4));
		Mob sheep = helper.spawn(EntityTypes.SHEEP, new BlockPos(5, 1, 3));
		Mob zombie = helper.spawn(EntityTypes.ZOMBIE, new BlockPos(3, 1, 5));
		Cow far = helper.spawn(EntityTypes.COW, new BlockPos(20, 1, 20));
		List<Mob> mobs = List.of(cow, sheep, zombie, far);
		try {
			helper.assertTrue(EmptyNight.silence(level, List.of(player), 8, 0) == 0, "silenced for no time");
			int silenced = EmptyNight.silence(level, List.of(player), 8, 100);
			MobTamperImpl tamper = MobTamperImpl.INSTANCE;
			helper.assertTrue(silenced == 2 && tamper.isSilenced(cow) && tamper.isSilenced(sheep) && EmptyNight.silencedByIt(cow), "the animals near: " + silenced);
			helper.assertTrue(!tamper.isTampered(zombie) && !tamper.isTampered(far), "a monster or a far animal silenced");
			helper.assertTrue(!tamper.isFrozen(cow) && !tamper.isFacing(cow), "the quiet froze or turned an animal");
			// Each renewal lasts 220 ticks, never past 23500, and none outside the window.
			EmptyNight.Window quiet = EmptyNight.quiet(3);
			helper.assertTrue(EmptyNight.silenceTicks(3 * DAY + 12_000, quiet) == 220 && EmptyNight.silenceTicks(3 * DAY + 23_400, quiet) == 100
					&& EmptyNight.silenceTicks(3 * DAY + 23_500, quiet) == 0 && EmptyNight.silenceTicks(3 * DAY + 11_999, quiet) == 0, "the quiet's length");
		} finally {
			mobs.forEach(m -> {
				MobTamperImpl.INSTANCE.release(m);
				m.discard();
			});
		}
		helper.succeed();
	}

	/** The switch's revert drops the night set now (the count stays), clears the spawn rule's snapshot, and runs again harmlessly. */
	@GameTest
	public void theSwitchsRevertClearsTheNight(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		AtmosphereData data = AtmosphereData.get(server);
		EmptyNight.Memory before = data.emptyNight();
		EmptyNight.Snapshot snapshot = EmptyNight.snapshot();
		try {
			long now = helper.getLevel().getDefaultClockTime();
			long night = Math.floorDiv(now, DAY);
			data.setEmptyNight(new EmptyNight.Memory(night, night, 3, night, Optional.empty()));
			EmptyNight.snapshot(new EmptyNight.Snapshot(Optional.of(EmptyNight.quiet(night)), List.of(), 96));
			EmptyNight.revert(server);
			helper.assertTrue(data.emptyNight().night() == EmptyNight.NEVER && data.emptyNight().count() == 3 && EmptyNight.snapshot().quiet().isEmpty()
					&& EmptyNight.windowNow(server).isEmpty(), "the revert left the night: " + data.emptyNight());
			EmptyNight.revert(server);
			helper.assertTrue(data.emptyNight().night() == EmptyNight.NEVER && data.emptyNight().count() == 3, "the revert is not idempotent");
		} finally {
			data.setEmptyNight(before);
			EmptyNight.snapshot(snapshot);
		}
		helper.succeed();
	}

	// --- 07 ---

	/** The tamper takes a name only out of view and records it first; the ledger's undo gives it back, shown as before. */
	@GameTest(structure = YARD)
	public void unnameTakesANameOnlyOutOfViewAndTheUndoGivesItBack(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerLevel level = helper.getLevel();
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(6, 1, 6));
		Cow plain = helper.spawn(EntityTypes.COW, new BlockPos(9, 1, 6));
		String cause = "test:sc1/unname";
		TraceLedger ledger = TraceLedger.get(level.getServer());
		try {
			cow.setCustomName(Component.literal("Daisy"));
			cow.setCustomNameVisible(true);
			helper.assertFalse(MobTamperImpl.INSTANCE.unname(cow, cause, (l, box) -> false), "a name taken in view");
			helper.assertTrue(cow.hasCustomName(), "the name went in view");
			helper.assertFalse(MobTamperImpl.INSTANCE.unname(plain, cause, (l, box) -> true), "a mob without a name was unnamed");
			int size = ledger.entries().size();
			helper.assertTrue(MobTamperImpl.INSTANCE.unname(cow, cause, (l, box) -> true), "the name was not taken out of view");
			helper.assertTrue(!cow.hasCustomName() && !cow.isCustomNameVisible() && !MobTamperImpl.INSTANCE.isTampered(cow), "the name is still there, or it is held");
			TraceLedger.Entry entry = ledger.entries().getLast();
			helper.assertTrue(ledger.entries().size() == size + 1 && entry.kind() == TraceLedger.Kind.NAME && entry.cause().equals(cause)
					&& entry.entity().equals(Optional.of(cow.getUUID())) && TraceLedger.storedName(level, entry).map(Component::getString).orElse("").equals("Daisy"),
					"not ledgered as its name: " + entry);
			helper.assertTrue(Services.traces().forced().undo(level, entry) == TraceService.UndoResult.DONE && cow.hasCustomName()
					&& cow.getCustomName().getString().equals("Daisy") && cow.isCustomNameVisible() && !ledger.entries().contains(entry), "the undo did not give it back");
		} finally {
			ledger.entries().stream().filter(e -> e.cause().equals(cause)).toList().forEach(ledger::remove);
			cow.discard();
			plain.discard();
		}
		helper.succeed();
	}

	/** The card: the player's pet first, then the mob nearest their base; never seen, never with someone near, the owner near, or the player near and awake. */
	@GameTest(structure = YARD)
	public void theNameIsGonePrefersThePlayersPetAndRefusesNearOrSeen(GameTestHelper helper) {
		floor(helper, Blocks.STONE);
		ServerLevel level = helper.getLevel();
		BlockPos base = helper.absolutePos(new BlockPos(12, 1, 12));
		ServerPlayer target = at(helper, new Vec3(12.5, 1, 90.5), 0);
		ServerPlayer friend = at(helper, new Vec3(-60.5, 1, 12.5), 0);
		home(target, base);
		Watched online = new Watched(target, friend);
		Wolf pet = helper.spawn(EntityTypes.WOLF, new BlockPos(20, 1, 20));
		Cow cow = helper.spawn(EntityTypes.COW, new BlockPos(13, 1, 13));
		Wolf friends = helper.spawn(EntityTypes.WOLF, new BlockPos(3, 1, 20));
		Cow rider = helper.spawn(EntityTypes.COW, new BlockPos(3, 1, 3));
		Cow ridden = helper.spawn(EntityTypes.COW, new BlockPos(4, 1, 3));
		List<Mob> mobs = List.of(pet, cow, friends, rider, ridden);
		TraceLedger ledger = TraceLedger.get(level.getServer());
		try {
			pet.setTame(true, false);
			pet.setOwnerReference(EntityReference.of(target.getUUID()));
			friends.setTame(true, false);
			friends.setOwnerReference(EntityReference.of(friend.getUUID()));
			for (Mob mob : mobs) {
				mob.setCustomName(Component.literal("n" + mob.getId()));
			}
			rider.startRiding(ridden, true, false);
			NameGoneCard card = new NameGoneCard();
			AtmosphereData data = new AtmosphereData();
			long[] day = {10};
			card.watch = () -> online.watch;
			card.everyone = l -> List.copyOf(online.online);
			card.outOfView = (l, box) -> true;
			card.data = s -> data;
			card.day = s -> day[0];
			card.bases = (s, d) -> List.of(base);
			List<NameGoneCard.Candidate> candidates = card.candidates(target, level);
			helper.assertTrue(candidates.size() == 5 && candidates.getFirst().mob() == pet && candidates.getFirst().owned(), "not the player's pet first: " + candidates);
			helper.assertTrue(candidates.get(1).mob() == cow, "not the one nearest the base next: " + candidates);
			helper.assertTrue(why(candidates, rider).contains("riding") && why(candidates, ridden).contains("riding"), "a rider or ridden mob may lose its name");
			helper.assertTrue(card.contextFits(target, level), "the card does not fit");

			// The owner online near their own pet: never (the friend is 63 from it; at 30 they count).
			move(helper, friend, new Vec3(3.5, 1, 50.5), 0);
			helper.assertTrue(why(card.candidates(target, level), friends).contains("owner"), "a pet taken with its owner near");
			move(helper, friend, new Vec3(3.5, 1, 30.5), 0);
			helper.assertTrue(why(card.candidates(target, level), friends).contains("within 16"), "someone within 16");
			move(helper, friend, new Vec3(-60.5, 1, 12.5), 0);
			// The player near and awake: no; near and asleep: yes, but not their own pet (its owner is near).
			move(helper, target, new Vec3(12.5, 1, 40.5), 0);
			List<NameGoneCard.Candidate> near = card.candidates(target, level);
			helper.assertTrue(why(near, cow).contains("awake") && why(near, pet).contains("awake"), "taken with the player near");
			target.setSleepingPos(helper.absolutePos(new BlockPos(12, 1, 40)));
			List<NameGoneCard.Candidate> asleep = card.candidates(target, level);
			helper.assertTrue(why(asleep, cow).equals("may") && why(asleep, pet).contains("owner"), "asleep: " + asleep);
			target.clearSleepingPos();
			move(helper, target, new Vec3(12.5, 1, 90.5), 0);
			card.outOfView = (l, box) -> !box.intersects(cow.getBoundingBox());
			helper.assertTrue(why(card.candidates(target, level), cow).contains("in view"), "a mob seen lost its name");
			card.outOfView = (l, box) -> true;
			MobTamperImpl.INSTANCE.freeze(cow, 100);
			helper.assertTrue(why(card.candidates(target, level), cow).contains("held"), "a held mob lost its name");
			MobTamperImpl.INSTANCE.release(cow);

			// The fire takes the pet's, ledgered, and counts in the world's record; then the caps hold for a fire that is not forced.
			helper.assertTrue(card.fire(new FireContext(target, level, false, false, RandomSource.create(1))) == FireResult.FIRED && !pet.hasCustomName()
					&& cow.hasCustomName(), "the fire did not take the pet's name");
			helper.assertTrue(data.sc07().count() == 1 && data.sc07().lastDay() == 10, "not counted: " + data.sc07());
			helper.assertTrue(ledger.entries().stream().anyMatch(e -> e.kind() == TraceLedger.Kind.NAME && e.cause().equals(NameGoneCard.CAUSE)
					&& e.entity().equals(Optional.of(pet.getUUID()))), "not ledgered");
			helper.assertTrue(card.fire(new FireContext(target, level, false, false, RandomSource.create(1))) == FireResult.SKIPPED && cow.hasCustomName()
					&& !card.contextFits(target, level), "a second the same day");
			day[0] = 13;
			helper.assertTrue(card.contextFits(target, level), "three days later it does not fit");
			helper.assertTrue(card.fire(new FireContext(target, level, false, true, RandomSource.create(1))) == FireResult.FIRED && !cow.hasCustomName(),
					"a forced fire did not take the next one");
		} finally {
			for (Mob mob : mobs) {
				ledger.entries().stream().filter(e -> e.entity().equals(Optional.of(mob.getUUID()))).toList().forEach(ledger::remove);
				mob.stopRiding();
				mob.discard();
			}
		}
		helper.succeed();
	}

	private static String why(List<NameGoneCard.Candidate> candidates, Mob mob) {
		return candidates.stream().filter(c -> c.mob() == mob).findFirst().map(c -> c.refusal().orElse("may")).orElse("missing");
	}

	// --- fog places on the client ---
}

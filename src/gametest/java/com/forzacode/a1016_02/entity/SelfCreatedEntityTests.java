package com.forzacode.a1016_02.entity;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Stream;

import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.HerobrineEvents;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.SelfCreated;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.entity.sc.HisView;
import com.forzacode.a1016_02.entity.sc.HisViewPayload;
import com.forzacode.a1016_02.entity.sc.HisViewRules;
import com.forzacode.a1016_02.entity.sc.Nameless;
import com.forzacode.a1016_02.entity.sc.NamelessConfig;
import com.forzacode.a1016_02.entity.sc.NamelessPayload;
import com.forzacode.a1016_02.entity.sc.NamelessReachPayload;
import com.forzacode.a1016_02.entity.sc.NamelessRules;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The self-created layer's entity parts (docs/SELF_CREATED.md): the figure's gone event with where he stood and his way out
 * (10's call), the friend without a name (02: the card's fit, the arms, the payload, the client's pure rule) and his view as
 * the world's picture (03: the arm rules, the report, the files and their putting back, the camera math, the crop, the PNG).
 * Each arm test makes its own {@link Nameless} or {@link HisView} on its own hooks, so nothing here reads or changes the
 * shared test server's story; the client's frames are the dev client's check list.
 */
public class SelfCreatedEntityTests {
	private static final String YARD = "a1016_02:accident/yard";

	/** One FIGURE_LEFT as a listener saw it. */
	private record Left(Vec3 stoodAt, float yaw, List<Vec3> path, String variant, @Nullable UUID appearedFor, boolean seen) {
	}

	/** The recorder, registered once for the run; each test reads only its own figures' events (by the UUID they appeared for). */
	private static final class Listen {
		static final List<Left> LEFT = Collections.synchronizedList(new ArrayList<>());

		static {
			HerobrineEvents.FIGURE_LEFT.register((level, stoodAt, yaw, path, variant, appearedFor, seen) -> {
				if (appearedFor != null) {
					LEFT.add(new Left(stoodAt, yaw, path, variant, appearedFor, seen));
				}
			});
		}

		/** Registers the recorder (class initialisation) before a test's figure can go. */
		static void start() {
		}

		static List<Left> of(UUID appearedFor) {
			synchronized (LEFT) {
				return LEFT.stream().filter(l -> appearedFor.equals(l.appearedFor())).toList();
			}
		}
	}

	private static void floor(GameTestHelper helper, int size) {
		for (int x = 0; x < size; x++) {
			for (int z = 0; z < size; z++) {
				helper.setBlock(x, 0, z, Blocks.STONE);
				for (int y = 1; y < 5; y++) {
					helper.setBlock(x, y, z, Blocks.AIR);
				}
			}
		}
	}

	private static <T> T roundTrip(StreamCodec<ByteBuf, T> codec, T value) {
		ByteBuf buf = Unpooled.buffer();
		try {
			codec.encode(buf, value);
			return codec.decode(buf);
		} finally {
			buf.release();
		}
	}

	// --- 10: FIGURE_LEFT from the figure ---

	/**
	 * A ridge figure seen by A, then running off: once he is gone (out of A's view), FIGURE_LEFT fires once with his spawn
	 * feet and facing as where he stood, his way out sampled every 2 blocks from there (oldest first, at most 24), "ridge",
	 * whom he appeared for and seen.
	 */
	@GameTest(structure = YARD, maxTicks = 400)
	public void aFigureGoneFiresFigureLeftOnceWithWhereHeStoodAndHisWayOut(GameTestHelper helper) {
		Listen.start();
		floor(helper, 24);
		Vec3 himRel = new Vec3(6.5, 1.0, 12.5);
		Vec3 himFeet = helper.absoluteVec(himRel);
		Vec3 aFeet = himFeet.add(-4.0, 0.0, 0.0);
		ServerPlayer a = TwoPlayerFigureGameTests.player(helper, GameType.SURVIVAL, aFeet, HimEntity.yawToward(aFeet, himFeet) + 25.0F);
		HimEntity him = TwoPlayerFigureGameTests.watchedBy(helper, Variant.RIDGE, himRel, 90.0F, new CopyOnWriteArrayList<>(List.of(a)), true);
		him.setSpawnDistance(40.0);
		him.appearFor(a.getUUID());
		helper.startSequence()
				.thenExecuteAfter(10, () -> {
					helper.assertTrue(him.everSeen() && !him.isRemoved(), "not seen, or gone: " + him.goneWhy());
					helper.assertTrue(Listen.of(a.getUUID()).isEmpty(), "announced while still out");
					him.walkAway(Variant.Gait.RUN);
				})
				.thenExecuteAfter(60, () -> {
					helper.assertTrue(him.wayOut().size() >= 2, "he left no way out: " + him.wayOut() + " at " + him.position());
					TwoPlayerFigureGameTests.look(a, aFeet, HimEntity.yawToward(aFeet, himFeet) + 180.0F); // A turns away
				})
				.thenWaitUntil(() -> helper.assertTrue(him.isRemoved(), "still out: " + him.phase()))
				.thenExecute(() -> {
					List<Left> events = Listen.of(a.getUUID());
					helper.assertTrue(events.size() == 1, "announced " + events.size() + " times");
					Left left = events.getFirst();
					helper.assertTrue(left.stoodAt().distanceTo(himFeet) < 0.01, "stood at " + left.stoodAt() + ", spawned at " + himFeet);
					helper.assertTrue(Math.abs(left.yaw() - 90.0F) < 1.0E-3, "facing " + left.yaw());
					helper.assertTrue("ridge".equals(left.variant()) && left.seen(), "variant " + left.variant() + ", seen " + left.seen());
					List<Vec3> path = left.path();
					helper.assertTrue(!path.isEmpty() && path.size() <= HerobrineEvents.FIGURE_PATH_MAX, "path " + path);
					Vec3 last = left.stoodAt();
					for (Vec3 sample : path) {
						helper.assertTrue(SpotFinder.horizontal(sample, last) >= HimEntity.WAY_OUT_STEP - 1.0E-6, "samples closer than 2 blocks: " + path);
						last = sample;
					}
					helper.assertTrue(SpotFinder.horizontal(path.getLast(), himFeet) > SpotFinder.horizontal(path.getFirst(), himFeet), "not his way out: " + path);
					helper.assertTrue(him.leftAnnounced(), "the figure does not know it was announced");
				})
				.thenSucceed();
	}

	/** A figure that never moved and is swept (frozen, out of view) is announced once: where he stood, no way out, unseen. */
	@GameTest
	public void aSweptFigureIsAnnouncedOnceWithNoWayOut(GameTestHelper helper) {
		Listen.start();
		floor(helper, 8);
		HimEntity him = RushAndDimensionGameTests.watchedFigure(helper, Variant.CLOSE, new Vec3(3.5, 1.0, 3.5), 45.0F, List.of());
		UUID nobody = UUID.randomUUID();
		him.appearFor(nobody);
		helper.runAfterDelay(4, () -> {
			him.sweptAway(helper.getLevel());
			him.sweptAway(helper.getLevel());
			List<Left> events = Listen.of(nobody);
			helper.assertTrue(events.size() == 1, "announced " + events.size() + " times");
			Left left = events.getFirst();
			helper.assertTrue(left.path().isEmpty() && !left.seen() && "close".equals(left.variant()), "announced " + left);
			helper.assertTrue(left.stoodAt().distanceTo(helper.absoluteVec(new Vec3(3.5, 1.0, 3.5))) < 0.01 && Math.abs(left.yaw() - 45.0F) < 1.0E-3,
					"stood at " + left.stoodAt() + " facing " + left.yaw());
			helper.assertTrue(him.isRemoved(), "not removed");
			helper.succeed();
		});
	}

	/** A figure that goes under is announced with no way out (he never walked off), seen by the watcher. */
	@GameTest(skyAccess = true, maxTicks = 300, padding = 8)
	public void aFigureThatGoesUnderIsAnnouncedWithNoWayOut(GameTestHelper helper) {
		Listen.start();
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				for (int y = 0; y <= 6; y++) {
					Block block = y <= 2 ? Blocks.STONE : y <= 5 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK;
					helper.setBlock(x, y, z, block);
				}
			}
		}
		ServerPlayer watcher = RushAndDimensionGameTests.mockPlayer(helper, helper.absoluteVec(new Vec3(3.5, 7.0, 10.5)), 180.0F, 20.0F);
		HimEntity him = RushAndDimensionGameTests.watchedFigure(helper, Variant.RIDGE, new Vec3(3.5, 7.0, 3.5), 0.0F, List.of(watcher));
		him.appearFor(watcher.getUUID());
		helper.runAfterDelay(3, () -> {
			Optional<String> refusal = him.forceGoUnder();
			helper.assertTrue(refusal.isEmpty(), "he would not go under: " + refusal.orElse(""));
		});
		helper.succeedWhen(() -> {
			helper.assertTrue(him.isRemoved(), "still out: " + him.phase());
			List<Left> events = Listen.of(watcher.getUUID());
			helper.assertTrue(events.size() == 1, "announced " + events.size() + " times");
			helper.assertTrue(events.getFirst().path().isEmpty() && events.getFirst().seen(), "announced " + events.getFirst());
		});
	}

	// --- 02: nameless ---

	/** Hooks for a test's own arms: who is online, the clock, the gates, the fog, and every payload sent. */
	private static final class NameHooks implements Nameless.Hooks {
		final Map<UUID, ServerPlayer> online = new HashMap<>();
		final List<ServerPlayer> others = new ArrayList<>();
		final List<NamelessPayload> sent = new ArrayList<>();
		long play = 1000L;
		Optional<String> story = Optional.empty();
		Optional<String> common = Optional.empty();
		int sky = 15;
		double fog = 0.5;
		/** The target's client's report: its drawn fog covers half of a player from 30 blocks. */
		double reach = 30.0;
		boolean shared;
		boolean canSend = true;

		NameHooks with(ServerPlayer... players) {
			for (ServerPlayer player : players) {
				online.put(player.getUUID(), player);
			}
			return this;
		}

		@Override
		public long playTicks(MinecraftServer server, UUID player) {
			return play;
		}

		@Override
		public Optional<ServerPlayer> online(MinecraftServer server, UUID player) {
			return Optional.ofNullable(online.get(player));
		}

		@Override
		public boolean send(ServerPlayer player, NamelessPayload payload) {
			if (!canSend) {
				return false;
			}
			sent.add(payload);
			return true;
		}

		@Override
		public Optional<String> storyRefusal(MinecraftServer server) {
			return story;
		}

		@Override
		public Optional<String> commonRefusal(ServerPlayer target) {
			return common;
		}

		@Override
		public List<ServerPlayer> others(ServerPlayer target) {
			return others;
		}

		@Override
		public int skyLight(ServerPlayer target) {
			return sky;
		}

		@Override
		public double fogAmount(ServerPlayer target) {
			return fog;
		}

		@Override
		public double reach(ServerPlayer target) {
			return reach;
		}

		@Override
		public boolean shared(ServerPlayer target) {
			return shared;
		}
	}

	/**
	 * The card fits only with another participant 48 to 64 blocks off and nobody nearer, the target outdoors, a fog on, nobody
	 * sharing the moment and a band their own client's fog leaves; never past the gates.
	 */
	@GameTest
	public void namelessFitsOnlyWithAFriend48To64InFogOutdoors(GameTestHelper helper) {
		NamelessConfig config = new NamelessConfig();
		helper.assertTrue(NamelessRules.fit(List.of(50.0), 15, 0.5, config).isEmpty(), "a friend at 50 in fog outdoors");
		helper.assertTrue(NamelessRules.fit(List.of(48.0), 10, 0.1, config).isEmpty() && NamelessRules.fit(List.of(64.0), 10, 0.1, config).isEmpty(),
				"the band's ends and the thresholds");
		helper.assertTrue(NamelessRules.fit(List.of(), 15, 0.5, config).isPresent(), "alone");
		helper.assertTrue(NamelessRules.fit(List.of(30.0), 15, 0.5, config).isPresent(), "a friend inside the shared radius");
		helper.assertTrue(NamelessRules.fit(List.of(70.0), 15, 0.5, config).isPresent(), "a friend past 64");
		helper.assertTrue(NamelessRules.fit(List.of(55.0, 90.0), 15, 0.5, config).isEmpty(), "one friend in the band is enough");
		helper.assertTrue(NamelessRules.fit(List.of(30.0, 55.0), 15, 0.5, config).isPresent(), "someone beside the target would see the name");
		helper.assertTrue(NamelessRules.fit(List.of(50.0), 9, 0.5, config).isPresent(), "indoors");
		helper.assertTrue(NamelessRules.fit(List.of(50.0), 15, 0.09, config).isPresent(), "no fog");
		helper.assertTrue(NamelessRules.fit(List.of(50.0), 15, Double.NaN, config).isPresent(), "an unknown fog");
		// The band the target's own drawn fog leaves (their client's report): 24 or the report, to 64, at least 4 deep.
		helper.assertTrue(NamelessRules.bandRefusal(10.0, config).isEmpty() && NamelessRules.bandRefusal(60.0, config).isEmpty(), "a band");
		helper.assertTrue(NamelessRules.bandRefusal(60.5, config).isPresent() && NamelessRules.bandRefusal(71.0, config).isPresent(), "no band");
		helper.assertTrue(NamelessRules.bandRefusal(Double.NaN, config).isPresent(), "no report");
		helper.assertTrue(Math.abs(NamelessRules.reach(ScreenshotSpot.Fog.fromCamera(100.0), config) - 50.0) < 1.0E-9, "the report");
		helper.assertTrue(NamelessRules.sendReach(Float.NaN, 40.0F, 0) && !NamelessRules.sendReach(40.0F, 41.0F, 5) && NamelessRules.sendReach(40.0F, 43.0F, 5)
				&& NamelessRules.sendReach(40.0F, 40.0F, NamelessRules.REACH_EVERY_TICKS) && !NamelessRules.sendReach(Float.NaN, Float.NaN, 99),
				"when the client sends");
		helper.assertTrue(NamelessRules.freshReach(40.0, NamelessRules.REACH_MAX_AGE_TICKS) == 40.0
				&& Double.isNaN(NamelessRules.freshReach(40.0, NamelessRules.REACH_MAX_AGE_TICKS + 1)) && Double.isNaN(NamelessRules.freshReach(Double.NaN, 0)),
				"a fresh report");
		helper.assertTrue(NamelessReachPayload.TYPE.id().toString().equals("a1016_02:entity/sc02_reach")
				&& roundTrip(NamelessReachPayload.CODEC, new NamelessReachPayload(37.5F)).equals(new NamelessReachPayload(37.5F)), "the report's payload");

		// The live shape with two real players: B 55 blocks east of A.
		ServerPlayer a = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ServerPlayer b = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		a.snapTo(helper.absoluteVec(new Vec3(1.5, 1.0, 1.5)), 0.0F, 0.0F);
		b.snapTo(helper.absoluteVec(new Vec3(56.5, 1.0, 1.5)), 0.0F, 0.0F);
		NameHooks hooks = new NameHooks().with(a, b);
		hooks.others.add(b);
		Nameless nameless = new Nameless(hooks);
		helper.assertTrue(nameless.fit(a).isEmpty(), "B 55 off: " + nameless.fit(a));
		b.snapTo(helper.absoluteVec(new Vec3(31.5, 1.0, 1.5)), 0.0F, 0.0F);
		helper.assertTrue(nameless.fit(a).isPresent(), "B 30 off fits");
		b.snapTo(helper.absoluteVec(new Vec3(56.5, 1.0, 1.5)), 0.0F, 0.0F);
		hooks.shared = true;
		helper.assertTrue(nameless.fit(a).isPresent(), "fits while someone shares the moment");
		hooks.shared = false;
		hooks.reach = 71.0; // a clear dusk-fog night at 16 chunks: half fogged only past 64
		helper.assertTrue(nameless.fit(a).isPresent(), "fits where their client can hide no name");
		hooks.reach = Double.NaN;
		helper.assertTrue(nameless.fit(a).isPresent(), "fits without their client's report");
		hooks.reach = 30.0;
		hooks.common = Optional.of("the story holds it");
		helper.assertTrue(nameless.fit(a).isPresent(), "the common gates do not hold it");
		helper.succeed();
	}

	/**
	 * An arm sends the time and the hide total; it runs out on the player's own play clock (OFF sent), ends on PARTICIPATION
	 * false, a spectator, the story, the switch's revert ({@code disarmAll}) and the client's spent report; a client that
	 * cannot take it is never armed.
	 */
	@GameTest
	public void namelessArmsRunOutAndEndOnLeave(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer a = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		NameHooks hooks = new NameHooks().with(a);
		Nameless nameless = new Nameless(hooks);
		NamelessConfig config = NamelessConfig.get();
		long ticks = config.armTicks();
		helper.assertTrue(ticks == ModConfig.realTicks(20 * 60), "20 minutes is " + ticks);

		helper.assertTrue(nameless.arm(a, ticks, false) == FireResult.FIRED && nameless.isArmed(a.getUUID()), "not armed");
		NamelessPayload armed = hooks.sent.getLast();
		helper.assertTrue(armed.armed() && armed.ticksLeft() == ticks && armed.hideTicks() == config.hideTicks() && armed.hideTicks() == 600,
				"sent " + armed);
		hooks.play += ticks - 1;
		nameless.check(server);
		helper.assertTrue(nameless.isArmed(a.getUUID()) && nameless.ticksLeft(server, a.getUUID()) == 1, "ran out early");
		hooks.play += 1;
		nameless.check(server);
		helper.assertTrue(!nameless.isArmed(a.getUUID()) && hooks.sent.getLast().equals(NamelessPayload.OFF), "did not run out");

		nameless.arm(a, ticks, false);
		nameless.onParticipation(server, a.getUUID(), false);
		helper.assertTrue(!nameless.isArmed(a.getUUID()) && hooks.sent.getLast().equals(NamelessPayload.OFF), "kept after leaving");

		nameless.arm(a, ticks, false);
		hooks.online.put(a.getUUID(), (ServerPlayer) helper.makeMockServerPlayer(GameType.SPECTATOR)); // A turned spectator
		nameless.check(server);
		helper.assertFalse(nameless.isArmed(a.getUUID()), "kept for a spectator");
		hooks.online.put(a.getUUID(), a);

		nameless.arm(a, ticks, false);
		hooks.story = Optional.of("the story holds it");
		nameless.check(server);
		helper.assertFalse(nameless.isArmed(a.getUUID()), "kept once the story holds it");
		helper.assertTrue(nameless.arm(a, ticks, false) == FireResult.SKIPPED && !nameless.isArmed(a.getUUID()), "armed while the story holds it");
		hooks.story = Optional.empty();

		nameless.arm(a, ticks, true);
		nameless.disarmAll(server);
		nameless.disarmAll(server); // the switch's revert, idempotent
		helper.assertFalse(nameless.isArmed(a.getUUID()), "kept after the revert");

		nameless.arm(a, ticks, false);
		nameless.spent(a);
		helper.assertFalse(nameless.isArmed(a.getUUID()), "kept after the client spent it");

		hooks.canSend = false;
		helper.assertTrue(nameless.arm(a, ticks, false) == FireResult.SKIPPED && !nameless.isArmed(a.getUUID()), "armed a client that cannot take it");
		helper.succeed();
	}

	// --- 03: his view ---

	/** Hooks for a test's own 03: the server kind, the host, the clock, the base, the folder, and what was sent. */
	private static final class ViewHooks implements HisView.Hooks {
		final EntityData data = new EntityData();
		final Map<UUID, ServerPlayer> online = new HashMap<>();
		final List<HisViewPayload> sent = new ArrayList<>();
		boolean integrated = true;
		@Nullable UUID host;
		Stage stage = Stage.PROXIMITY;
		@Nullable BlockPos base;
		long time = 18000L;
		boolean fog;
		boolean dComplete;
		Optional<String> common = Optional.empty();
		Path folder;

		ViewHooks(Path folder) {
			this.folder = folder;
		}

		@Override
		public boolean integrated(MinecraftServer server) {
			return integrated;
		}

		@Override
		public boolean isHost(ServerPlayer player) {
			return player.getUUID().equals(host);
		}

		@Override
		public EntityData data(MinecraftServer server) {
			return data;
		}

		@Override
		public Stage stage(MinecraftServer server) {
			return stage;
		}

		@Override
		public Optional<String> commonRefusal(ServerPlayer host) {
			return common;
		}

		@Override
		public @Nullable BlockPos base(ServerPlayer host) {
			return base;
		}

		@Override
		public long timeOfDay(MinecraftServer server) {
			return time;
		}

		@Override
		public boolean fogCounts(MinecraftServer server) {
			return fog;
		}

		@Override
		public boolean send(ServerPlayer player, HisViewPayload payload) {
			sent.add(payload);
			return true;
		}

		@Override
		public Optional<ServerPlayer> online(MinecraftServer server, UUID player) {
			return Optional.ofNullable(online.get(player));
		}

		@Override
		public Path worldFolder(MinecraftServer server) {
			return folder;
		}

		@Override
		public boolean dComplete(MinecraftServer server) {
			return dComplete;
		}

		/** The layer's switch as this test has it (the live one is never touched). */
		boolean enabled = true;

		@Override
		public boolean enabled() {
			return enabled;
		}
	}

	/** A folder of its own for one test inside the test world's folder (the layer writes only inside a world's folder). */
	private static Path testFolder(GameTestHelper helper, String name) {
		return SelfCreated.worldFolder(helper.getLevel().getServer()).resolve("sc4_test").resolve(name + "_" + UUID.randomUUID());
	}

	private static void deleteTree(Path folder) {
		if (!Files.exists(folder)) {
			return;
		}
		try (Stream<Path> walk = Files.walk(folder)) {
			for (Path path : walk.sorted(Comparator.reverseOrder()).toList()) {
				Files.deleteIfExists(path);
			}
		} catch (Exception e) {
			// a test's own folder; nothing else is touched
		}
	}

	/**
	 * A figure's first sighting set up for the host arms the host's client with that figure; the report from the host sets the
	 * world's flag once; a report from anyone else, or before any arm, is ignored; the debug's forced next sighting skips the
	 * distances.
	 */
	@GameTest
	public void hisViewArmsTheHostAndTheReportSetsTheFlagOnce(GameTestHelper helper) {
		floor(helper, 8);
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		ServerPlayer host = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ServerPlayer guest = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		host.snapTo(helper.absoluteVec(new Vec3(1.5, 1.0, 1.5)), 0.0F, 0.0F);
		ViewHooks hooks = new ViewHooks(testFolder(helper, "arm"));
		hooks.host = host.getUUID();
		hooks.online.put(host.getUUID(), host);
		hooks.online.put(guest.getUUID(), guest);
		hooks.base = helper.absolutePos(new BlockPos(1, 1, 1));
		HisView view = new HisView(hooks);
		HimEntity him = FigureApi.spawn(level, Variant.RIDGE, helper.absoluteVec(new Vec3(5.5, 1.0, 5.5)), 0.0F, null, Watchers.of(level))
				.orElseThrow(() -> helper.assertionException("the figure did not spawn"));
		try {
			helper.assertFalse(view.report(host), "a report before any arm counted");
			him.appearFor(guest.getUUID());
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.isEmpty() && view.lastRefusal().orElse("").contains("host"), "armed for a guest: " + view.lastRefusal());
			him.appearFor(host.getUUID());
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.equals(List.of(new HisViewPayload(him.getId()))) && view.armedFigure() == him.getId(), "not armed: "
					+ view.lastRefusal());
			helper.assertFalse(view.report(guest), "a guest's report counted");
			helper.assertTrue(view.report(host) && hooks.data.sc03Done(), "the host's report did not set the flag");
			helper.assertFalse(view.report(host), "counted twice");
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.size() == 1 && view.lastRefusal().orElse("").contains("already"), "armed again once done");

			// The debug's next sighting: the host far from the base, in Traces.
			hooks.data.setSc03Done(false);
			hooks.stage = Stage.TRACES;
			host.snapTo(helper.absoluteVec(new Vec3(1.5, 1.0, 1.5)).add(200.0, 0.0, 0.0), 0.0F, 0.0F);
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.size() == 1, "armed in Traces far from the base");
			view.forceNext();
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.size() == 2 && !view.forcing(), "the forced arm: " + view.lastRefusal());
			hooks.integrated = false;
			view.forceNext();
			view.onAppeared(level, him);
			helper.assertTrue(hooks.sent.size() == 2, "armed on a dedicated server");
		} finally {
			him.discard();
			deleteTree(hooks.folder);
		}
		helper.succeed();
	}

	/**
	 * The files: the picture is written only over an existing {@code icon.png}, the old one kept once as the copy (never
	 * replaced by a later picture), the world's marker set before it, all inside the world's folder; putting it back writes
	 * the copy as {@code icon.png} once, only after the picture was taken (FIX-SC-FINAL: the marker counts as taken when
	 * the server never heard); Ending D's afterward does it once; the reset puts it back and forgets.
	 */
	@GameTest
	public void hisViewKeepsTheOldPictureOnceAndPutsItBackOnce(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = testFolder(helper, "files");
		ViewHooks hooks = new ViewHooks(folder);
		HisView view = new HisView(hooks);
		byte[] old = {1, 2, 3, 4};
		byte[] first = HisViewRules.png(2, 2, new int[] {0xFF0000, 0x00FF00, 0x0000FF, 0xFFFFFF});
		byte[] second = HisViewRules.png(1, 1, new int[] {0x123456});
		Path icon = folder.resolve(HisViewRules.ICON);
		Path before = folder.resolve(HisViewRules.BEFORE);
		try {
			helper.assertTrue(HisView.writePicture(folder, first).isPresent() && !Files.exists(icon) && !Files.exists(before),
					"a picture written into a world with no icon.png");
			helper.assertTrue(SelfCreated.writeInWorld(folder, HisViewRules.ICON, old), "the test's own icon");
			helper.assertTrue(HisView.writePicture(folder, first).isEmpty(), "the picture was not written");
			helper.assertTrue(Arrays.equals(Files.readAllBytes(icon), first) && Arrays.equals(Files.readAllBytes(before), old), "icon or copy wrong");
			helper.assertTrue(HisView.writePicture(folder, second).isEmpty() && Arrays.equals(Files.readAllBytes(before), old)
					&& Arrays.equals(Files.readAllBytes(icon), second), "the copy was replaced by a later picture");
			helper.assertTrue(HisView.marked(folder) && view.taken(server) && !hooks.data.sc03Done(), "the picture's marker was not set");

			// The server never heard (no report): Ending D's afterward still puts it back, once, and the world counts it.
			helper.assertFalse(view.afterward(server), "put back before Ending D's afterward");
			hooks.dComplete = true;
			helper.assertTrue(view.afterward(server) && Arrays.equals(Files.readAllBytes(icon), old) && hooks.data.sc03Restored() && hooks.data.sc03Done()
					&& !HisView.marked(folder), "not put back");
			SelfCreated.writeInWorld(folder, HisViewRules.ICON, second); // a picture vanilla took since
			helper.assertFalse(view.afterward(server), "put back twice");
			helper.assertTrue(view.restore(server).equals("already put back") && Arrays.equals(Files.readAllBytes(icon), second), "the revert ran twice");

			helper.assertTrue(view.reset(server).equals("already put back") && !hooks.data.sc03Done() && !hooks.data.sc03Restored(), "the reset");
			helper.assertTrue(view.restore(server).equals("not taken") && Arrays.equals(Files.readAllBytes(icon), second), "put back before it was taken");
			hooks.data.setSc03Done(true);
			helper.assertTrue(view.restore(server).equals("put back") && Arrays.equals(Files.readAllBytes(icon), old), "after a reset");
			try (Stream<Path> files = Files.walk(folder)) {
				helper.assertTrue(files.allMatch(p -> p.startsWith(folder) && !p.getFileName().toString().endsWith(".tmp")), "a file outside or a temp left");
			}
		} finally {
			deleteTree(folder);
		}
		helper.succeed();
	}

	/**
	 * FIX-SC-FINAL: a picture whose report never reached the server (the game closed first, a lost packet, a new server
	 * run that forgot the arm) is still the world's one and is still put back. The client sets the world's marker before it
	 * writes the picture, so the switch's revert at the next start puts it back once and the world counts it taken, in a
	 * world whose {@code entity.dat} never heard of it.
	 */
	@GameTest
	public void hisViewPutsBackAPictureTheServerNeverHeardOf(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = testFolder(helper, "unheard");
		Path icon = folder.resolve(HisViewRules.ICON);
		byte[] old = {9, 8, 7};
		byte[] his = HisViewRules.png(1, 1, new int[] {0x445566});
		try {
			helper.assertTrue(SelfCreated.writeInWorld(folder, HisViewRules.ICON, old), "the test's own icon");
			helper.assertTrue(HisView.writePicture(folder, his).isEmpty() && Arrays.equals(Files.readAllBytes(icon), his), "the picture was not written");
			// The next run: a new 03 with nothing in memory and a world flag never set.
			ViewHooks hooks = new ViewHooks(folder);
			HisView view = new HisView(hooks);
			helper.assertTrue(view.taken(server) && view.line(server).startsWith("03: done"), "the world does not count the picture: " + view.line(server));
			helper.assertTrue(view.restore(server).equals("put back") && Arrays.equals(Files.readAllBytes(icon), old), "the revert did not put it back");
			helper.assertTrue(hooks.data.sc03Done() && hooks.data.sc03Restored() && !HisView.marked(folder), "the flags or the marker after the revert");
			helper.assertTrue(view.restore(server).equals("already put back") && new HisView(new ViewHooks(folder)).restore(server).equals("not taken"),
					"put back twice");
		} finally {
			deleteTree(folder);
		}
		helper.succeed();
	}

	/**
	 * The switch (ARCHITECTURE, the layer's rule 3): with the layer off on this client the world list shows the world's old
	 * picture, so the icon follows the switch before that world is opened again; with the layer on, or nothing kept, it is
	 * vanilla's. A picture whose report lands after the switch went off is recorded and put back at once.
	 */
	@GameTest
	public void hisViewFollowsTheSwitchInTheWorldListAndOnTheReport(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = testFolder(helper, "switch");
		Path odd = testFolder(helper, "switch_odd");
		Path icon = folder.resolve(HisViewRules.ICON);
		Path before = folder.resolve(HisViewRules.BEFORE);
		byte[] old = {1, 2, 3, 4};
		byte[] his = HisViewRules.png(1, 1, new int[] {0x123456});
		try {
			helper.assertTrue(SelfCreated.writeInWorld(folder, HisViewRules.ICON, old), "the test's own icon");
			helper.assertTrue(icon.equals(HisView.listedIcon(icon, false)) && icon.equals(HisView.listedIcon(icon, true)), "nothing kept: vanilla's");
			helper.assertTrue(HisView.listedIcon(null, false) == null, "no icon at all");
			helper.assertTrue(HisView.writePicture(folder, his).isEmpty(), "the picture was not written");
			helper.assertTrue(icon.equals(HisView.listedIcon(icon, true)), "the layer on: his picture");
			Path shown = HisView.listedIcon(icon, false);
			helper.assertTrue(before.equals(shown) && Arrays.equals(Files.readAllBytes(shown), old) && Arrays.equals(Files.readAllBytes(icon), his),
					"the layer off: the old picture, and nothing written");
			Files.createDirectories(odd.resolve(HisViewRules.BEFORE));
			Path oddIcon = odd.resolve(HisViewRules.ICON);
			helper.assertTrue(oddIcon.equals(HisView.listedIcon(oddIcon, false)), "a folder where the copy should be");

			// The report lands after the switch went off (its revert found nothing taken): recorded, then put back at once.
			ServerPlayer host = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
			ViewHooks hooks = new ViewHooks(folder);
			hooks.host = host.getUUID();
			HisView view = new HisView(hooks);
			helper.assertTrue(view.arm(host, 77), "not armed");
			hooks.enabled = false;
			helper.assertTrue(view.report(host) && hooks.data.sc03Done() && hooks.data.sc03Restored() && Arrays.equals(Files.readAllBytes(icon), old),
					"a report after the switch went off kept his picture");
			helper.assertTrue(view.restore(server).equals("already put back"), "put back twice");
		} finally {
			deleteTree(folder);
			deleteTree(odd);
		}
		helper.succeed();
	}

}

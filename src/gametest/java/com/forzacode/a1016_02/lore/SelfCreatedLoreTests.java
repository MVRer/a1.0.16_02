package com.forzacode.a1016_02.lore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Stream;

import com.forzacode.a1016_02.core.CardRegistry;
import com.forzacode.a1016_02.core.CardTag;
import com.forzacode.a1016_02.core.EventCard;
import com.forzacode.a1016_02.core.FireResult;
import com.forzacode.a1016_02.core.Habit;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.SelfCreated;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.core.Tier;
import com.forzacode.a1016_02.core.TraceLedger;
import com.forzacode.a1016_02.core.TraceService;
import com.forzacode.a1016_02.lore.sc.RecordConfig;
import com.forzacode.a1016_02.lore.sc.RecordData;
import com.forzacode.a1016_02.lore.sc.RecordRules;
import com.forzacode.a1016_02.lore.sc.TheRecord;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import org.jspecify.annotations.Nullable;

/**
 * The self-created layer's lore part (docs/SELF_CREATED.md, 14): the fake last played time, the two files and when the world
 * list shows each beat, the version's arm at a stop, the version for good, the canon seed once (through the real
 * {@code /seed}), and the statistics credited for his removals and taken back. Each test makes its own {@link TheRecord} on its
 * own hooks and folder, so nothing here reads or changes the shared test server's story; the {@code /seed} test uses the live
 * one and resets it. The world list itself is the dev client's check list.
 */
public class SelfCreatedLoreTests {
	private static final ZoneId UTC = ZoneOffset.UTC;
	private static final LocalTime ONE = LocalTime.of(1, 0);
	private static final LocalTime HALF_FOUR = LocalTime.of(4, 30);

	private static long at(int month, int day, int hour, int minute) {
		return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, UTC).toInstant().toEpochMilli();
	}

	private static LocalTime timeOf(long millis) {
		return ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(millis), UTC).toLocalTime();
	}

	/** Hooks for a test's own record: the server kind, the host, the clock, the story, the players, a folder of its own. */
	private static final class Hooks implements TheRecord.Hooks {
		final RecordData data = new RecordData();
		final Map<UUID, ServerPlayer> online = new HashMap<>();
		final List<ServerPlayer> participants = new ArrayList<>();
		final Map<UUID, GlobalPos> bases = new HashMap<>();
		final Set<String> flags = new LinkedHashSet<>();
		final Path folder;
		boolean integrated = true;
		@Nullable UUID host;
		Stage stage = Stage.TRACES;
		long day = 10L;
		long time = 15000L;
		long now = at(10, 16, 12, 0);
		boolean hardcore;
		Optional<String> story = Optional.empty();
		Optional<String> common = Optional.empty();

		Hooks(Path folder) {
			this.folder = folder;
		}

		@Override
		public boolean integrated(MinecraftServer server) {
			return integrated;
		}

		@Override
		public @Nullable UUID host(MinecraftServer server) {
			return host;
		}

		@Override
		public RecordData data(MinecraftServer server) {
			return data;
		}

		@Override
		public Stage stage(MinecraftServer server) {
			return stage;
		}

		@Override
		public long day(MinecraftServer server) {
			return day;
		}

		@Override
		public long timeOfDay(MinecraftServer server) {
			return time;
		}

		@Override
		public long nowMillis() {
			return now;
		}

		@Override
		public Path worldFolder(MinecraftServer server) {
			return folder;
		}

		@Override
		public Predicate<String> flags(MinecraftServer server) {
			return flags::contains;
		}

		@Override
		public boolean hardcore(MinecraftServer server) {
			return hardcore;
		}

		@Override
		public Optional<String> storyRefusal(MinecraftServer server) {
			return story;
		}

		@Override
		public Optional<String> commonRefusal(ServerPlayer player) {
			return common;
		}

		@Override
		public List<ServerPlayer> participants(MinecraftServer server) {
			return participants;
		}

		@Override
		public Optional<GlobalPos> base(ServerPlayer player) {
			return Optional.ofNullable(bases.get(player.getUUID()));
		}

		@Override
		public Optional<ServerPlayer> online(MinecraftServer server, UUID player) {
			return Optional.ofNullable(online.get(player));
		}

		@Override
		public List<ServerPlayer> players(MinecraftServer server) {
			return List.copyOf(online.values());
		}
	}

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

	private static RecordRules.ServerFile readFile(Path folder) throws Exception {
		return RecordRules.tag(Files.readAllBytes(folder.resolve(RecordRules.FILE))).map(RecordRules.ServerFile::load).orElseThrow();
	}

	// --- (a): the fake time ---

	// --- the files and the beats ---

	/**
	 * The record's files: the card's arm writes (a) with a nonce; a start that finds the nonce in the seen file makes (a) done
	 * on that day and writes it out; a night stop 2 days later from Telling arms (b) with the stop's time; a finished hardcore
	 * line of the host's reads the version for good; the switch's revert writes the file empty; nothing on a dedicated server.
	 */
	@GameTest
	public void theRecordWritesItsFileOnArmAndStopAndReadsWhatTheListShowed(GameTestHelper helper) throws Exception {
		MinecraftServer server = helper.getLevel().getServer();
		Path folder = testFolder(helper, "record");
		Hooks hooks = new Hooks(folder);
		ServerPlayer host = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ServerPlayer guest = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		hooks.host = host.getUUID();
		TheRecord record = new TheRecord(hooks);
		try {
			helper.assertTrue(record.fit(host).isEmpty(), "the host does not fit: " + record.fit(host));
			helper.assertTrue(record.fit(guest).isPresent(), "a guest fits");
			helper.assertTrue(record.armLast(server, false) == FireResult.FIRED, "not armed");
			long nonce = hooks.data.lastNonce();
			RecordRules.ServerFile file = readFile(folder);
			helper.assertTrue(file.last().equals(Optional.of(new RecordRules.Beat(nonce, false))) && file.version().isEmpty() && !file.forever(),
					"after the arm: " + file);
			helper.assertTrue(record.fit(host).isPresent(), "fits again while armed");

			hooks.now += 3_600_000L;
			hooks.time = 16_000L;
			record.onStopping(server);
			file = readFile(folder);
			helper.assertTrue(file.stopMillis() == hooks.now && file.stopTimeOfDay() == 16_000L && file.last().isPresent() && file.version().isEmpty(),
					"the stop: " + file);

			record.onStarted(server); // nothing shown yet: still armed
			helper.assertTrue(hooks.data.lastArmed() && !hooks.data.lastDone(), "done before it was shown");
			SelfCreated.writeInWorld(folder, RecordRules.SEEN_FILE, RecordRules.bytes(RecordRules.saveSeen(Set.of(nonce))));
			hooks.day = 12L;
			record.onStarted(server);
			helper.assertTrue(!hooks.data.lastArmed() && hooks.data.lastDone() && hooks.data.lastShownDay() == 12L, "not done after it was shown");
			helper.assertTrue(readFile(folder).last().isEmpty(), "the file still arms (a)");
			helper.assertTrue(record.fit(host).isPresent(), "fits once done");

			hooks.stage = Stage.TELLING;
			hooks.day = 13L;
			record.onStopping(server);
			helper.assertTrue(readFile(folder).version().isEmpty(), "(b) armed one day after");
			hooks.day = 14L;
			hooks.time = 6_000L;
			record.onStopping(server);
			helper.assertTrue(readFile(folder).version().isEmpty(), "(b) armed at a day stop");
			hooks.time = 18_000L;
			record.onStopping(server);
			file = readFile(folder);
			helper.assertTrue(file.version().isPresent() && file.version().get().nonce() == hooks.data.versionNonce() && hooks.data.versionArmed(),
					"(b) not armed at a night stop 2 days after: " + file);

			hooks.hardcore = true;
			hooks.flags.add("ending:ended");
			record.onStopping(server);
			helper.assertFalse(readFile(folder).forever(), "for good without the host's line finished");
			hooks.flags.add("ending:line_finished=" + guest.getUUID());
			record.onStopping(server);
			helper.assertFalse(readFile(folder).forever(), "for good on a guest's line");
			hooks.flags.add("ending:line_finished=" + host.getUUID());
			record.onStopping(server);
			helper.assertTrue(readFile(folder).forever(), "not for good on the host's finished line");

			record.revert(server);
			file = readFile(folder);
			helper.assertTrue(file.last().isEmpty() && file.version().isEmpty() && !file.forever(), "the revert left a beat: " + file);
			record.revert(server); // idempotent

			Path other = testFolder(helper, "dedicated");
			Hooks dedicated = new Hooks(other);
			dedicated.integrated = false;
			TheRecord onDedicated = new TheRecord(dedicated);
			onDedicated.armLast(server, false);
			onDedicated.onStopping(server);
			helper.assertFalse(Files.exists(other.resolve(RecordRules.FILE)), "a file on a dedicated server");
			deleteTree(other);
		} finally {
			deleteTree(folder);
		}
		helper.succeed();
	}

	// --- (c): /seed ---

	/** (c) on a test's own record: from Proximity once, never in Traces, never past the gates; the debug's arm skips the stage. */
	@GameTest
	public void theSeedIsTheCanonOneOnceFromProximity(GameTestHelper helper) {
		Hooks hooks = new Hooks(testFolder(helper, "seed"));
		TheRecord record = new TheRecord(hooks);
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		CommandSourceStack source = player.createCommandSourceStack();
		CommandSourceStack console = helper.getLevel().getServer().createCommandSourceStack();
		String real = "123";
		helper.assertTrue(record.seedText(source, real).equals(real), "the canon seed in Traces");
		hooks.stage = Stage.PROXIMITY;
		hooks.common = Optional.of("combat");
		helper.assertTrue(record.seedText(source, real).equals(real), "the canon seed past the gates");
		hooks.common = Optional.empty();
		helper.assertTrue(record.seedText(console, real).equals(real), "the canon seed to the console");
		helper.assertTrue(record.seedText(source, real).equals(RecordRules.CANON_SEED), "not the canon seed from Proximity");
		helper.assertTrue(record.seedText(source, real).equals(real) && hooks.data.seedIsDone(), "the canon seed twice");
		Hooks forced = new Hooks(testFolder(helper, "seed_forced"));
		TheRecord debug = new TheRecord(forced);
		debug.forceSeed();
		helper.assertTrue(debug.seedText(source, real).equals(RecordRules.CANON_SEED) && !debug.seedForced(), "the debug's arm");
		helper.succeed();
	}

	/** The real {@code /seed} (vanilla's command, the mixin, the live record): "Seed: [canon]" once after the debug's arm, then the real one. */
	@GameTest
	public void theRealSeedCommandAnswersTheCanonSeedOnce(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		List<Component> said = new ArrayList<>();
		CommandSource recorder = new CommandSource() {
			@Override
			public void sendSystemMessage(Component message) {
				said.add(message);
			}

			@Override
			public boolean acceptsSuccess() {
				return true;
			}

			@Override
			public boolean acceptsFailure() {
				return true;
			}

			@Override
			public boolean shouldInformAdmins() {
				return false;
			}
		};
		CommandSourceStack source = player.createCommandSourceStack().withSource(recorder)
				.withPermission(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER); // as an op runs it on a dedicated server
		String realSeed = String.valueOf(helper.getLevel().getSeed());
		try {
			TheRecord.LIVE.reset(server);
			TheRecord.LIVE.forceSeed();
			server.getCommands().performPrefixedCommand(source, "seed");
			server.getCommands().performPrefixedCommand(source, "seed");
			helper.assertTrue(said.size() == 2, "said " + said);
			helper.assertTrue(said.get(0).getString().equals("Seed: [" + RecordRules.CANON_SEED + "]"), "first: " + said.get(0).getString());
			helper.assertTrue(said.get(1).getString().equals("Seed: [" + realSeed + "]"), "second: " + said.get(1).getString());
		} finally {
			TheRecord.LIVE.reset(server); // the test server's record as a fresh world has it
			TheRecord.LIVE.clear();
		}
		helper.succeed();
	}

	// --- (d): the statistics ---

	private static TraceLedger.Entry remove(ServerLevel level, BlockPos pos, String cause) {
		return new TraceLedger.Entry(TraceLedger.Kind.REMOVE, cause, 1L, GlobalPos.of(level.dimension(), pos), Optional.empty(),
				Optional.of(Blocks.TORCH.defaultBlockState()), Optional.empty(), Optional.empty(), 0, 0);
	}

	private static TraceLedger.Entry takeStack(ServerLevel level, BlockPos pos, String cause) {
		return new TraceLedger.Entry(TraceLedger.Kind.REMOVE_STACK, cause, 1L, GlobalPos.of(level.dimension(), pos), Optional.empty(), Optional.empty(),
				Optional.empty(), Optional.of(new ItemStack(Items.BREAD, 5)), 3, 0);
	}

	/**
	 * A placed torch he removes counts once in "Times Mined" and a stack of 5 bread he takes 5 in "Times Dropped", for the
	 * participant whose base is nearest within 64 (else the nearest participant within 64; nobody past it); never a natural
	 * block, what others left, a give-back, Ending D's or the figure's own dig, nor in the Nether. The switch's revert takes it
	 * back (never under 0).
	 */
	@GameTest
	public void statsAreCreditedForHisRemovalsAndTakenBack(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		MinecraftServer server = level.getServer();
		Hooks hooks = new Hooks(testFolder(helper, "stats"));
		TheRecord record = new TheRecord(hooks);
		ServerPlayer a = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		ServerPlayer b = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		BlockPos spot = helper.absolutePos(new BlockPos(1, 1, 1));
		a.snapTo(Vec3.atCenterOf(spot.offset(3, 0, 0)), 0.0F, 0.0F); // A stands 3 off
		b.snapTo(Vec3.atCenterOf(spot.offset(50, 0, 0)), 0.0F, 0.0F);
		hooks.participants.addAll(List.of(a, b));
		hooks.online.put(a.getUUID(), a);
		hooks.online.put(b.getUUID(), b);
		hooks.bases.put(a.getUUID(), GlobalPos.of(level.dimension(), spot.offset(40, 0, 0)));
		hooks.bases.put(b.getUUID(), GlobalPos.of(level.dimension(), spot.offset(10, 0, 0))); // B's base is nearest
		var torch = Stats.BLOCK_MINED.get(Blocks.TORCH);
		var bread = Stats.ITEM_DROPPED.get(Items.BREAD);
		int aTorch = a.getStats().getValue(torch);
		int bTorch = b.getStats().getValue(torch);
		int bBread = b.getStats().getValue(bread);

		record.onTraced(level, remove(level, spot, "world:sc08"), true);
		helper.assertTrue(b.getStats().getValue(torch) == bTorch + 1 && a.getStats().getValue(torch) == aTorch, "not B's (the nearest base)");
		record.onTraced(level, takeStack(level, spot, "atmosphere:chest"), false);
		helper.assertTrue(b.getStats().getValue(bread) == bBread + 5, "the stack of 5 bread");
		record.onTraced(level, remove(level, spot, "world:sc08"), false);
		for (String cause : List.of("world:left/t0rch/torch", "lore:left/F07", TraceService.GIVE_BACK_CAUSE, "ending:d/cairn", "entity:goes_under")) {
			record.onTraced(level, remove(level, spot, cause), true);
		}
		helper.assertTrue(b.getStats().getValue(torch) == bTorch + 1, "counted a natural block or a cause that never counts");
		ServerLevel nether = server.getLevel(Level.NETHER);
		if (nether != null) {
			record.onTraced(nether, remove(nether, spot, "world:sc08"), true);
			helper.assertTrue(b.getStats().getValue(torch) == bTorch + 1, "counted in the Nether");
		}
		// No base within 64: the nearest participant within 64 (A, 3 off); nobody within 64: nobody.
		hooks.bases.clear();
		record.onTraced(level, remove(level, spot, "world:sc08"), true);
		helper.assertTrue(a.getStats().getValue(torch) == aTorch + 1, "not the nearest participant");
		a.snapTo(Vec3.atCenterOf(spot.offset(70, 0, 0)), 0.0F, 0.0F);
		b.snapTo(Vec3.atCenterOf(spot.offset(0, 0, 80)), 0.0F, 0.0F);
		record.onTraced(level, remove(level, spot, "world:sc08"), true);
		helper.assertTrue(a.getStats().getValue(torch) == aTorch + 1 && b.getStats().getValue(torch) == bTorch + 1, "credited past 64");
		hooks.story = Optional.of("the story holds it");
		a.snapTo(Vec3.atCenterOf(spot.offset(3, 0, 0)), 0.0F, 0.0F);
		record.onTraced(level, remove(level, spot, "world:sc08"), true);
		helper.assertTrue(a.getStats().getValue(torch) == aTorch + 1, "counted while the story holds it");

		helper.assertTrue(hooks.data.awards().size() == 3, "awards kept: " + hooks.data.awards());
		record.revert(server);
		helper.assertTrue(a.getStats().getValue(torch) == aTorch && b.getStats().getValue(torch) == bTorch && b.getStats().getValue(bread) == bBread,
				"not taken back");
		helper.assertTrue(hooks.data.awards().isEmpty(), "awards left after the revert");
		record.revert(server); // idempotent
		helper.assertTrue(a.getStats().getValue(torch) == aTorch, "taken back twice");
		deleteTree(hooks.folder);
		helper.succeed();
	}
}

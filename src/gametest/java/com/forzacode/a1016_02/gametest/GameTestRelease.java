package com.forzacode.a1016_02.gametest;

import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.forzacode.a1016_02.gametest.mixin.GameTestInfoAccessor;
import com.forzacode.a1016_02.gametest.mixin.PlayerListAccessor;

import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.players.PlayerList;

/**
 * Test runs only (the game test mod, never the mod's jar): between two batches, when no test is running, lets go of
 * what finished tests left behind so the test server's heap does not grow with every batch.
 * <ul>
 * <li>Every ServerPlayer's constructor puts an advancements tracker (about 1 MB: the progress of every advancement, which
 * also holds the player) and a stats counter into the player list under its UUID; vanilla removes them only in
 * {@code PlayerList.remove}, which a mock player that never joined is never given. Entries of players not in the list
 * are dropped, as {@code remove} would have; a player still online (a test that placed one, real_join) is untouched.</li>
 * <li>The runner keeps every test's GameTestInfo to the end of the run, and with it the test's sequences and
 * run-at-tick lambdas, which hold the test's helper, its mock players and whatever else they captured. A finished
 * test never runs them again (a rerun gets a fresh GameTestInfo), so they are cleared.</li>
 * </ul>
 */
public final class GameTestRelease {
	private static final Logger LOGGER = LoggerFactory.getLogger("a1016_02_gametest");

	private GameTestRelease() {
	}

	/** Called at the start of every batch (vanilla starts one only once the previous one is done). */
	public static void betweenBatches(MinecraftServer server, Iterable<GameTestInfo> infos) {
		int tests = 0;
		for (GameTestInfo info : infos) {
			if (!info.isDone()) {
				continue;
			}
			GameTestInfoAccessor access = (GameTestInfoAccessor) info;
			if (access.a1016_02$sequences().isEmpty() && access.a1016_02$runAtTickTimeMap().isEmpty()) {
				continue;
			}
			access.a1016_02$sequences().clear();
			access.a1016_02$runAtTickTimeMap().clear();
			tests++;
		}
		PlayerList list = server.getPlayerList();
		Map<UUID, ?> online = list.getPlayersByUUID();
		PlayerListAccessor maps = (PlayerListAccessor) list;
		int advancements = drop(maps.a1016_02$advancements(), online);
		int stats = drop(maps.a1016_02$stats(), online);
		if (tests > 0 || advancements > 0 || stats > 0) {
			LOGGER.info("[a1016 test] released {} finished tests' callbacks, {} offline players' advancements, {} stats",
					tests, advancements, stats);
		}
	}

	private static int drop(Map<UUID, ?> map, Map<UUID, ?> online) {
		int before = map.size();
		map.keySet().removeIf(uuid -> !online.containsKey(uuid));
		return before - map.size();
	}
}

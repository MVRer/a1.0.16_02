package com.forzacode.a1016_02.world;

import java.lang.reflect.Method;
import java.util.UUID;

import com.forzacode.a1016_02.core.GameClock;
import com.forzacode.a1016_02.core.HerobrineState;
import com.forzacode.a1016_02.core.ModConfig;
import com.forzacode.a1016_02.core.Stage;
import com.forzacode.a1016_02.world.sc2.kit.Snapshot;
import com.mojang.authlib.GameProfile;

import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/**
 * The live world's story and clock as a test sets them (the stage, the played hours: what the live snapshot and the
 * arrivals read), kept to be put back when it ends, and players really in the server's list who only watch (spectators:
 * every player counts for the arrivals' range rules, no spectator takes part). For tests in a test environment of their
 * own: nothing else runs while they change the world's state.
 */
final class LiveWorld {
	private final MinecraftServer server;
	private final Stage stage;
	private final long playTicks;

	private LiveWorld(MinecraftServer server) {
		this.server = server;
		this.stage = HerobrineState.get(server).stage();
		this.playTicks = GameClock.playTicks(server);
	}

	/** The world's stage and clock now, to be put back by {@link #restore}. */
	static LiveWorld keep(MinecraftServer server) {
		return new LiveWorld(server);
	}

	void stage(Stage now) {
		HerobrineState.get(server).setStage(server, now);
		Snapshot.refresh(server);
	}

	/** The world's played hours set to {@code hours} (its play clock moved), the live snapshot refreshed. */
	void hours(double hours) {
		long target = Math.round(hours * ModConfig.realTicks(3600));
		addPlayTicks(server, target - GameClock.playTicks(server));
		Snapshot.refresh(server);
	}

	/** The stage and the clock as they were, the live snapshot refreshed. */
	void restore() {
		HerobrineState.get(server).setStage(server, stage);
		addPlayTicks(server, playTicks - GameClock.playTicks(server));
		Snapshot.refresh(server);
	}

	private static void addPlayTicks(MinecraftServer server, long ticks) {
		try {
			Method m = HerobrineState.class.getDeclaredMethod("addPlayTicks", long.class);
			m.setAccessible(true);
			m.invoke(HerobrineState.get(server), ticks);
		} catch (ReflectiveOperationException e) {
			throw new IllegalStateException(e);
		}
	}

	/**
	 * A spectator really in the server's player list and in the overworld (the server's own {@code placeNewPlayer} over an
	 * embedded connection, as {@code MultiplayerCoreTests} joins its players), moved to ({@code x}, {@code z}).
	 */
	static ServerPlayer spectator(GameTestHelper helper, String name, double x, double y, double z) {
		MinecraftServer server = helper.getLevel().getServer();
		ServerLevel level = server.overworld();
		net.minecraft.server.network.CommonListenerCookie cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(
				new GameProfile(UUID.randomUUID(), name), false);
		ServerPlayer player = new ServerPlayer(server, level, cookie.gameProfile(), cookie.clientInformation()) {
			@Override
			public GameType gameMode() {
				return GameType.SPECTATOR;
			}

			@Override
			public boolean isSpectator() {
				return true;
			}

			@Override
			public boolean isClientAuthoritative() {
				return false;
			}
		};
		net.minecraft.network.Connection connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		move(player, x, y, z);
		return player;
	}

	static void move(ServerPlayer player, double x, double y, double z) {
		player.snapTo(x, y, z, 0.0F, 0.0F);
	}

	/** Disconnects a player as a client leaving does. */
	static void disconnect(ServerPlayer player) {
		if (!player.hasDisconnected()) {
			player.connection.disconnect(net.minecraft.network.chat.Component.literal("a1016 test done"));
		}
	}
}

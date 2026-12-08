package com.forzacode.a1016_02.director;

import static com.forzacode.a1016_02.director.DirectorTestSupport.card;
import static com.forzacode.a1016_02.director.DirectorTestSupport.rules;

import java.util.Locale;
import java.util.UUID;

import com.forzacode.a1016_02.core.Signature;
import com.forzacode.a1016_02.core.Tempo;
import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * v1.3's director tests (W-DIR2, D-077): a blind moment's recheck ({@link DirectorBrain#recheck}) fires a held or parked
 * card whose moment fits now, BLIND cards first, through every gate of a director tick and never drawing; a held BLIND
 * card goes back after {@code blindHold} (15 minutes) of unfit looks, parked; the dry runs' blind moments
 * ({@code simBlindPerHour}), and no tier frozen without them; the director
 * section's step to version 3; {@code /a1016 director}'s recheck line. Pure logic and dry runs with their own memories,
 * and one live call for a player who never joins. {@link DirectorMultiplayerTests} extends this.
 */
public class DirectorV13Tests extends DirectorV12Tests {

	/**
	 * {@code /a1016 director}'s recheck line (D-077): blind now or not, the counts and the last recheck, in
	 * {@code Locale.ROOT}; the counts are saved with the pacing. The live director's recheck for someone who does not take
	 * part does nothing: no pacing, no last recheck.
	 */
	@GameTest
	public void theDirectorCommandShowsTheRechecks(GameTestHelper helper) {
		DirectorRules rules = rules(Tempo.SLOW_BURN, Signature.CROSS_ROW);
		PacingMemory m = new PacingMemory();
		m.rechecks = 14;
		m.recheckFires = 2;
		PacingMemory loaded = PacingMemory.fromTag(m.toTag());
		helper.assertTrue(loaded.rechecks() == 14 && loaded.recheckFires() == 2 && PacingMemory.fromTag(new PacingMemory().toTag()).rechecks() == 0,
				"the counts were not saved: " + loaded.rechecks() + ", " + loaded.recheckFires());
		Locale before = Locale.getDefault();
		String blind;
		String calm;
		try {
			Locale.setDefault(Locale.forLanguageTag("es-ES"));
			long now = 3 * rules.hourTicks;
			blind = DirectorDebug.recheckLine("Ana", loaded, 64,new DirectorImpl.LastRecheck(now - rules.hourTicks / 60, "fired sim_blind_step"), now, rules);
			calm = DirectorDebug.recheckLine("Ana", new PacingMemory(), 0, null, now, rules);
		} finally {
			Locale.setDefault(before);
		}
		helper.assertTrue(blind.equals("director: Ana: blind for 3.2s | rechecks 14, 2 fired | last 0h01m ago: fired sim_blind_step"), "the line: " + blind);
		helper.assertTrue(calm.equals("director: Ana: not blind | rechecks 0, 0 fired"), "the calm line: " + calm);

		MinecraftServer server = helper.getLevel().getServer();
		Stranger stranger = new Stranger(helper.getLevel(), "a1016_w13", Vec3.atCenterOf(helper.absolutePos(BlockPos.ZERO)));
		DirectorImpl director = DirectorInit.director();
		director.recheck(server, stranger);
		helper.assertTrue(DirectorData.get(server).memory().find(stranger.getUUID()).isEmpty() && director.lastRecheck(stranger.getUUID()) == null,
				"a recheck for someone not taking part touched the director");
		helper.succeed();
	}

	/** A player that never joins the server. */
	private static final class Stranger extends ServerPlayer {
		Stranger(ServerLevel level, String name, Vec3 pos) {
			super(level.getServer(), level, new GameProfile(UUID.randomUUID(), name), ClientInformation.createDefault());
			GameType.SURVIVAL.updatePlayerAbilities(getAbilities());
			snapTo(pos, 0.0F, 0.0F);
		}

		@Override
		public GameType gameMode() {
			return GameType.SURVIVAL;
		}

		@Override
		public boolean isClientAuthoritative() {
			return false;
		}
	}
}

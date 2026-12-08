package com.forzacode.a1016_02.core;

import java.util.List;
import java.util.Optional;

import com.forzacode.a1016_02.world.WorldData;
import com.forzacode.a1016_02.world.WorldSites;
import com.forzacode.a1016_02.world.gen.ScarContext;
import com.forzacode.a1016_02.world.gen.ScarPlanner;
import com.forzacode.a1016_02.world.live.NewScarPlacer;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Tests for the core contract batch (fog limits, salts, sites, protected areas, clock); {@link TraceContractTests} extends this. */
public class CoreContractTests extends MultiplayerCoreTests {
	@GameTest
	public void siteUpdateKeepsIdTypeAndClaim(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		BlockPos far = new BlockPos(-29_000_000, 70, -29_000_123);
		SiteRegistry sites = Services.sites();
		SiteRegistry.Site site = sites.record(SiteType.TUNNEL_END, level.dimension(), far, 2);
		helper.assertTrue(sites.claim(site, "F99"), "claim failed");
		Optional<SiteRegistry.Site> moved = sites.update(site, far.east(9), 5);
		helper.assertTrue(moved.isPresent() && moved.get().id() == site.id() && moved.get().pos().equals(far.east(9)) && moved.get().size() == 5
				&& moved.get().type() == SiteType.TUNNEL_END && moved.get().claimedBy().equals(Optional.of("F99")), "update lost something");
		List<SiteRegistry.Site> found = sites.find(SiteType.TUNNEL_END, GlobalPos.of(level.dimension(), far.east(9)), 0);
		helper.assertTrue(found.stream().anyMatch(s -> s.id() == site.id()), "the moved site is not where it was moved");
		helper.assertTrue(sites.find(SiteType.TUNNEL_END, GlobalPos.of(level.dimension(), far), 0).stream().noneMatch(s -> s.id() == site.id()),
				"the site is still where it was");
		helper.assertTrue(sites.update(new SiteRegistry.Site(-1, SiteType.CUT, Level.OVERWORLD, far, 1, Optional.empty()), far, 1).isEmpty(),
				"an unknown site was updated");
		helper.succeed();
	}

	/** Sky access: the new-scar column scan starts at the top of the world. */
	@GameTest(skyAccess = true)
	public void newScarSkipsProtectedColumns(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		for (int x = 0; x < 8; x++) {
			for (int z = 0; z < 8; z++) {
				helper.setBlock(x, 0, z, Blocks.DIRT);
			}
		}
		BlockPos kept = new BlockPos(3, 3, 4);
		BlockPos bare = new BlockPos(5, 3, 4);
		helper.setBlock(kept, Blocks.OAK_LEAVES);
		helper.setBlock(bare, Blocks.OAK_LEAVES);
		BlockPos keptAbs = helper.absolutePos(kept);
		String id = "test:grove_" + keptAbs.toShortString();
		Services.protectedAreas().protect(id, level.dimension(), new BoundingBox(keptAbs.getX(), level.getMinY(), keptAbs.getZ(),
				keptAbs.getX(), level.getMaxY(), keptAbs.getZ()));
		try {
			List<NewScarPlacer.Edit> edits = NewScarPlacer.collectBare(level, helper.absolutePos(new BlockPos(4, 1, 4)), 2, chunk -> true);
			helper.assertTrue(edits.stream().anyMatch(e -> e.pos().equals(helper.absolutePos(bare))), "the unprotected leaves were not planned");
			helper.assertTrue(edits.stream().noneMatch(e -> e.pos().equals(keptAbs)), "a protected column was planned");
		} finally {
			Services.protectedAreas().unprotect(id);
		}
		helper.succeed();
	}

	@GameTest
	public void oneOffSitesAreRecordedOncePerWorld(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		ScarContext context = ScarContext.current();
		ScarPlanner planner = context == null ? null : context.planner(server.overworld());
		helper.assertTrue(planner != null, "no scar planner for the overworld");
		// The start already recorded them; starting again (or after a reroll) must not record them twice.
		planner.recordOneOffSites();
		planner.recordOneOffSites();
		WorldData data = WorldData.get(server);
		Optional<GlobalPos> hut = data.single(WorldSites.HUT);
		helper.assertTrue(hut.isPresent() == planner.ruinedHut().isPresent(), "the hut's record is not remembered");
		hut.ifPresent(pos -> helper.assertTrue(Services.sites().find(SiteType.RUINED_HUT, pos, 0).size() == 1, "the hut is recorded "
				+ Services.sites().find(SiteType.RUINED_HUT, pos, 0).size() + " times"));
		data.single(WorldSites.CORE_PYRAMID).ifPresent(pos -> helper.assertTrue(Services.sites().find(SiteType.OCEAN_PYRAMID, pos, 0).size() == 1,
				"the core pyramid is recorded more than once"));
		hut.ifPresent(pos -> {
			helper.assertFalse(WorldSites.isOtherSingle(WorldSites.HUT, pos), "the recorded hut counts as another one");
			helper.assertTrue(WorldSites.isOtherSingle(WorldSites.HUT, GlobalPos.of(pos.dimension(), pos.pos().east(64))),
					"a hut moved by a reroll would be recorded again");
		});
		helper.succeed();
	}

	@GameTest
	public void dayTicksAndStubTimewarp(GameTestHelper helper) {
		MinecraftServer server = helper.getLevel().getServer();
		long time = Math.floorMod(server.overworld().getOverworldClockTime(), GameClock.TICKS_PER_DAY);
		helper.assertTrue(GameClock.dayTicks(server) == GameClock.day(server) * GameClock.TICKS_PER_DAY + time, "dayTicks");
		helper.assertFalse(new Director.Stub().timewarp(server, 0).isEmpty(), "the stub's timewarp has no summary");
		helper.assertFalse(new MobTamper.Stub().isTampered(null), "the stub tampers");
		helper.succeed();
	}

	/** v1.2's contracts (D-073, D-074): the figure stub never shows a glimpse, PERSONAL is a tag like the others. */
	@GameTest
	public void figureStubNeverGlimpses(GameTestHelper helper) {
		ServerPlayer player = (ServerPlayer) helper.makeMockServerPlayer(GameType.SURVIVAL);
		Figure stub = new Figure.Stub();
		helper.assertFalse(stub.canGlimpse(player, player.position()), "the stub can glimpse");
		helper.assertTrue(stub.glimpse(player, player.position(), 0.0F) == FireResult.NO_SPOT, "the stub's glimpse is not NO_SPOT");
		helper.assertTrue(Services.figure() != null && CardTag.valueOf("PERSONAL") == CardTag.PERSONAL, "figure service or PERSONAL tag");
		helper.succeed();
	}
}
